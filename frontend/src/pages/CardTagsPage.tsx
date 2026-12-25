import {
  useEffect,
  useId,
  useRef,
  useState,
  type FormEvent,
  type KeyboardEvent,
  type ReactNode,
} from 'react';
import {
  keepPreviousData,
  useMutation,
  useQueries,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { Navigate } from 'react-router';
import {
  addCanonicalTagAlias,
  approveCanonicalProposal,
  approveTaggingRecommendation,
  createCanonicalProposal,
  createCanonicalTag,
  deleteCanonicalCardTagAssignment,
  getCanonicalCardTagAssignments,
  getCanonicalTag,
  getTaggingRecommendation,
  listCanonicalCardTagAudit,
  listCanonicalProposals,
  listCanonicalTags,
  listTaggingRecommendations,
  listTaggingVocabularyGaps,
  mergeCanonicalProposal,
  mergeCanonicalTag,
  rejectCanonicalProposal,
  rejectTaggingRecommendation,
  removeCanonicalTagAlias,
  updateCanonicalTag,
  upsertCanonicalCardTagAssignment,
  type CanonicalCardTagAssignment,
  type CanonicalCardTagAssignmentRequest,
  type CanonicalTag,
  type CanonicalTagConfidence,
  type CanonicalTagFamily,
  type CanonicalTagIntensity,
  type CanonicalTagProposal,
  type CanonicalTagProposalStatus,
  type CanonicalTagRequest,
  type CanonicalTagStatus,
  type CanonicalTagVisibility,
  type TaggingRecommendation,
  type TaggingRecommendationStatus,
  type TaggingVocabularyGap,
} from '../api/cardTags';
import { FormAlert } from '../components/FormAlert';
import { Pagination } from '../components/Pagination';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { formatDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import { useSession } from '../session/SessionProvider';
import styles from './CardTagsPage.module.css';

const PAGE_SIZE = 20;
const FAMILIES: CanonicalTagFamily[] = ['effect', 'condition', 'affinity'];
const VISIBILITIES: CanonicalTagVisibility[] = ['public', 'internal'];
const STATUSES: CanonicalTagStatus[] = ['active', 'merged'];
const PROPOSAL_STATUSES: CanonicalTagProposalStatus[] = [
  'pending',
  'approved',
  'rejected',
  'merged',
];
const INTENSITIES: CanonicalTagIntensity[] = ['strong', 'medium', 'weak'];
const CONFIDENCES: CanonicalTagConfidence[] = ['high', 'medium', 'low'];
const RECOMMENDATION_STATUSES: TaggingRecommendationStatus[] = [
  'pending',
  'approved',
  'rejected',
  'superseded',
];
const TABS = ['vocabulary', 'proposals', 'assignments', 'recommendations', 'gaps', 'audit'] as const;
type TabKey = (typeof TABS)[number];
type AssignmentFilter = 'all' | 'low' | 'automated' | 'unlocked';

function formatDateTime(value?: string | null): string {
  if (!value) return '—';
  return formatDate(value, { dateStyle: 'medium', timeStyle: 'short' }) || '—';
}

function parseAliases(value: string): string[] {
  return value
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
}

function TagPicker({
  label,
  searchLabel,
  value,
  onChange,
  excludeId,
}: {
  label: string;
  searchLabel: string;
  value: string;
  onChange: (value: string) => void;
  excludeId?: string;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [search, setSearch] = useState('');
  const debounced = useDebouncedValue(search.trim(), 250);
  const query = useQuery({
    queryKey: ['card-tags', 'picker', debounced],
    queryFn: () =>
      listCanonicalTags({
        q: debounced || undefined,
        status: 'active',
        pageSize: 20,
      }),
    placeholderData: keepPreviousData,
  });

  const items = (query.data?.items ?? []).filter((item) => item.id !== excludeId);

  useEffect(() => {
    if (query.isPending || !query.data || !value) return;
    if (!items.some((item) => item.id === value)) onChange('');
  }, [items, onChange, query.data, query.isPending, value]);

  return (
    <div className={styles.picker}>
      <label className="filter-field">
        <span className="filter-label">{searchLabel}</span>
        <span className="field">
          <input
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder={t('cardTags.merge.targetSearchPlaceholder')}
          />
        </span>
      </label>
      {query.isPending ? (
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      ) : query.isError ? (
        <FormAlert tone="error">{messageFor(query.error)}</FormAlert>
      ) : (
        <>
          <label className="filter-field">
            <span className="filter-label">{label}</span>
            <span className="field">
              <select value={value} onChange={(event) => onChange(event.target.value)}>
                <option value="">{t('cardTags.merge.selectTarget')}</option>
                {items.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.tag_key} — {item.label}
                  </option>
                ))}
              </select>
            </span>
          </label>
          {items.length === 0 ? (
            <p className={styles.note}>{t('cardTags.merge.empty')}</p>
          ) : null}
        </>
      )}
    </div>
  );
}

function TagForm({
  initial,
  onCancel,
  onSaved,
}: {
  initial?: CanonicalTag;
  onCancel: () => void;
  onSaved: (tag: CanonicalTag) => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const [tagKey, setTagKey] = useState(initial?.tag_key ?? '');
  const [label, setLabel] = useState(initial?.label ?? '');
  const [definition, setDefinition] = useState(initial?.definition ?? '');
  const [family, setFamily] = useState<CanonicalTagFamily>(initial?.family ?? 'effect');
  const [visibility, setVisibility] = useState<CanonicalTagVisibility>(
    initial?.visibility ?? 'public',
  );
  const [aliases, setAliases] = useState(initial?.aliases.join(', ') ?? '');

  const save = useMutation({
    mutationFn: (body: CanonicalTagRequest) =>
      initial ? updateCanonicalTag(initial.id, body) : createCanonicalTag(body),
    onSuccess: (saved) => {
      queryClient.setQueryData(['card-tags', 'tag', saved.id], saved);
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
      onSaved(saved);
    },
  });

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    save.mutate({
      tag_key: tagKey.trim(),
      label: label.trim(),
      definition: definition.trim(),
      family,
      visibility,
      aliases: parseAliases(aliases),
    });
  };

  return (
    <form className={styles.form} onSubmit={submit}>
      <div className={styles.formGrid}>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.fields.tagKey')}</span>
          <span className="field">
            <input
              value={tagKey}
              onChange={(event) => setTagKey(event.target.value)}
              pattern="[a-z0-9]+(-[a-z0-9]+)*"
              maxLength={100}
              required
            />
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.fields.family')}</span>
          <span className="field">
            <select
              value={family}
              onChange={(event) => setFamily(event.target.value as CanonicalTagFamily)}
            >
              {FAMILIES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.family.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.fields.visibility')}</span>
          <span className="field">
            <select
              value={visibility}
              onChange={(event) =>
                setVisibility(event.target.value as CanonicalTagVisibility)
              }
            >
              {VISIBILITIES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.visibility.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
      </div>
      <p className={styles.hint}>{t('cardTags.vocabulary.tagKeyHint')}</p>
      <label className="filter-field">
        <span className="filter-label">{t('cardTags.fields.label')}</span>
        <span className="field">
          <input
            value={label}
            onChange={(event) => setLabel(event.target.value)}
            maxLength={200}
            required
          />
        </span>
      </label>
      <label className="filter-field">
        <span className="filter-label">{t('cardTags.fields.definition')}</span>
        <span className="field">
          <textarea
            value={definition}
            onChange={(event) => setDefinition(event.target.value)}
            rows={4}
            required
          />
        </span>
      </label>
      <label className="filter-field">
        <span className="filter-label">{t('cardTags.fields.aliases')}</span>
        <span className="field">
          <input
            value={aliases}
            onChange={(event) => setAliases(event.target.value)}
            placeholder={t('cardTags.vocabulary.aliasesPlaceholder')}
          />
        </span>
      </label>
      <p className={styles.hint}>{t('cardTags.vocabulary.aliasesHint')}</p>
      {save.isError ? <FormAlert tone="error">{messageFor(save.error)}</FormAlert> : null}
      <div className={styles.formActions}>
        <button
          className="button ghost"
          type="button"
          disabled={save.isPending}
          onClick={onCancel}
        >
          {t('common.cancel')}
        </button>
        <button className="button primary" type="submit" disabled={save.isPending}>
          {save.isPending
            ? initial
              ? t('cardTags.actions.saving')
              : t('cardTags.actions.creating')
            : initial
              ? t('cardTags.actions.save')
              : t('cardTags.actions.create')}
        </button>
      </div>
    </form>
  );
}

function TagDetail({
  tag,
  onTagSelected,
}: {
  tag: CanonicalTag;
  onTagSelected: (id: string) => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);
  const [mergeOpen, setMergeOpen] = useState(false);
  const [mergeTarget, setMergeTarget] = useState('');
  const [aliasDraft, setAliasDraft] = useState('');
  const merged = tag.status === 'merged';

  const addAlias = useMutation({
    mutationFn: (alias: string) => addCanonicalTagAlias(tag.id, alias),
    onSuccess: (saved) => {
      queryClient.setQueryData(['card-tags', 'tag', tag.id], saved);
      setAliasDraft('');
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
    },
  });
  const removeAlias = useMutation({
    mutationFn: (alias: string) => removeCanonicalTagAlias(tag.id, alias),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
    },
  });
  const merge = useMutation({
    mutationFn: (targetId: string) => mergeCanonicalTag(tag.id, targetId),
    onSuccess: (resolved) => {
      queryClient.setQueryData(['card-tags', 'tag', resolved.id], resolved);
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
      setMergeOpen(false);
      onTagSelected(resolved.id);
    },
  });

  const submitAlias = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const alias = aliasDraft.trim();
    if (!alias) return;
    addAlias.mutate(alias);
  };

  return (
    <div className={styles.detail}>
      <div className={styles.detailHead}>
        <div>
          <p className="eyebrow">{t('cardTags.vocabulary.detail')}</p>
          <h3>
            {tag.label}{' '}
            <code className={styles.code}>{tag.tag_key}</code>
          </h3>
        </div>
        {!merged ? (
          <div className={styles.actions}>
            <button
              className="button ghost"
              type="button"
              aria-expanded={editing}
              onClick={() => setEditing((current) => !current)}
            >
              {editing ? t('common.cancel') : t('cardTags.actions.editTag')}
            </button>
            <button
              className="button danger"
              type="button"
              aria-expanded={mergeOpen}
              onClick={() => setMergeOpen((current) => !current)}
            >
              {t('cardTags.actions.mergeTag')}
            </button>
          </div>
        ) : null}
      </div>

      {merged ? (
        <p className={styles.note}>{t('cardTags.vocabulary.mergedNotice')}</p>
      ) : null}

      {editing && !merged ? (
        <TagForm
          key={tag.id}
          initial={tag}
          onCancel={() => setEditing(false)}
          onSaved={() => setEditing(false)}
        />
      ) : (
        <>
          <dl className={styles.facts}>
            <div>
              <dt>{t('cardTags.fields.tagKey')}</dt>
              <dd>
                <code className={styles.code}>{tag.tag_key}</code>
              </dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.label')}</dt>
              <dd>{tag.label}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.family')}</dt>
              <dd>{t(`cardTags.family.${tag.family}`)}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.visibility')}</dt>
              <dd>{t(`cardTags.visibility.${tag.visibility}`)}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.status')}</dt>
              <dd>{t(`cardTags.status.${tag.status}`)}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.version')}</dt>
              <dd>{tag.version}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.createdBy')}</dt>
              <dd>{tag.created_by ?? '—'}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.updatedBy')}</dt>
              <dd>{tag.updated_by ?? '—'}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.createdAt')}</dt>
              <dd>{formatDateTime(tag.created_at)}</dd>
            </div>
            <div>
              <dt>{t('cardTags.fields.updatedAt')}</dt>
              <dd>{formatDateTime(tag.updated_at)}</dd>
            </div>
            {tag.merged_into_id ? (
              <div>
                <dt>{t('cardTags.fields.mergedInto')}</dt>
                <dd>
                  <code className={styles.code}>{tag.merged_into_id}</code>
                </dd>
              </div>
            ) : null}
          </dl>
          <div className={styles.definitionBlock}>
            <h4>{t('cardTags.fields.definition')}</h4>
            <p className={styles.definitionText}>{tag.definition}</p>
          </div>
        </>
      )}

      <section className={styles.subsection} aria-label={t('cardTags.fields.aliases')}>
        <h4>{t('cardTags.fields.aliases')}</h4>
        {tag.aliases.length === 0 ? (
          <p className={styles.note}>{t('cardTags.vocabulary.noAliases')}</p>
        ) : (
          <ul className={styles.aliasList}>
            {tag.aliases.map((alias) => (
              <li key={alias}>
                <code>{alias}</code>
                {!merged ? (
                  <button
                    className={`button ghost ${styles.smallButton}`}
                    type="button"
                    aria-label={t('cardTags.vocabulary.removeAlias', { alias })}
                    disabled={removeAlias.isPending}
                    onClick={() => removeAlias.mutate(alias)}
                  >
                    {t('cardTags.actions.remove')}
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        )}
        {!merged ? (
          <form className={styles.inlineForm} onSubmit={submitAlias}>
            <label className="filter-field">
              <span className="filter-label">{t('cardTags.vocabulary.newAlias')}</span>
              <span className="field">
                <input
                  value={aliasDraft}
                  onChange={(event) => setAliasDraft(event.target.value)}
                  pattern="[a-z0-9]+(-[a-z0-9]+)*"
                  maxLength={100}
                  required
                />
              </span>
            </label>
            <button
              className="button"
              type="submit"
              disabled={addAlias.isPending || !aliasDraft.trim()}
            >
              {addAlias.isPending
                ? t('cardTags.vocabulary.addingAlias')
                : t('cardTags.vocabulary.addAlias')}
            </button>
          </form>
        ) : null}
        {addAlias.isError ? <FormAlert tone="error">{messageFor(addAlias.error)}</FormAlert> : null}
        {removeAlias.isError ? (
          <FormAlert tone="error">{messageFor(removeAlias.error)}</FormAlert>
        ) : null}
      </section>

      {mergeOpen && !merged ? (
        <section className={styles.subPanel} aria-label={t('cardTags.merge.title')}>
          <h4>{t('cardTags.merge.title')}</h4>
          <p className={styles.warningText}>
            {t('cardTags.merge.warning', { source: tag.tag_key })}
          </p>
          <TagPicker
            label={t('cardTags.merge.targetLabel')}
            searchLabel={t('cardTags.merge.targetSearch')}
            value={mergeTarget}
            onChange={setMergeTarget}
            excludeId={tag.id}
          />
          {merge.isError ? <FormAlert tone="error">{messageFor(merge.error)}</FormAlert> : null}
          <div className={styles.formActions}>
            <button
              className="button ghost"
              type="button"
              disabled={merge.isPending}
              onClick={() => {
                setMergeOpen(false);
                setMergeTarget('');
              }}
            >
              {t('common.cancel')}
            </button>
            <button
              className="button danger"
              type="button"
              disabled={!mergeTarget || merge.isPending}
              onClick={() => merge.mutate(mergeTarget)}
            >
              {merge.isPending ? t('cardTags.merge.merging') : t('cardTags.merge.confirm')}
            </button>
          </div>
        </section>
      ) : null}
    </div>
  );
}

function VocabularyTab() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [draftQuery, setDraftQuery] = useState('');
  const [query, setQuery] = useState('');
  const [family, setFamily] = useState<'' | CanonicalTagFamily>('');
  const [visibility, setVisibility] = useState<'' | CanonicalTagVisibility>('');
  const [status, setStatus] = useState<CanonicalTagStatus>('active');
  const [page, setPage] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);

  const list = useQuery({
    queryKey: ['card-tags', 'vocabulary', query, family, visibility, status, page],
    queryFn: () =>
      listCanonicalTags({
        q: query || undefined,
        family: family || undefined,
        visibility: visibility || undefined,
        status,
        pageSize: PAGE_SIZE,
        pageNumber: page,
      }),
    placeholderData: keepPreviousData,
  });

  const detail = useQuery({
    queryKey: ['card-tags', 'tag', selectedId],
    queryFn: () => getCanonicalTag(selectedId as string),
    enabled: selectedId != null,
  });

  const applySearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setQuery(draftQuery.trim());
    setPage(0);
  };

  const clearFilters = () => {
    setDraftQuery('');
    setQuery('');
    setFamily('');
    setVisibility('');
    setStatus('active');
    setPage(0);
  };

  const items = list.data?.items ?? [];

  return (
    <div className={styles.stack}>
      <div className={styles.toolbar}>
        <p className={styles.total}>
          {t('cardTags.total', { count: list.data?.total_count ?? 0 })}
        </p>
        <button
          className="button primary"
          type="button"
          aria-expanded={creating}
          onClick={() => {
            setCreating((current) => !current);
            setSelectedId(null);
          }}
        >
          {creating ? t('common.cancel') : t('cardTags.vocabulary.newTag')}
        </button>
      </div>

      <form className={styles.filters} onSubmit={applySearch}>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.vocabulary.searchLabel')}</span>
          <span className="field">
            <input
              type="search"
              value={draftQuery}
              onChange={(event) => setDraftQuery(event.target.value)}
              placeholder={t('cardTags.vocabulary.searchPlaceholder')}
            />
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.family.label')}</span>
          <span className="field">
            <select
              value={family}
              onChange={(event) => {
                setFamily(event.target.value as '' | CanonicalTagFamily);
                setPage(0);
              }}
            >
              <option value="">{t('cardTags.family.any')}</option>
              {FAMILIES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.family.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.visibility.label')}</span>
          <span className="field">
            <select
              value={visibility}
              onChange={(event) => {
                setVisibility(event.target.value as '' | CanonicalTagVisibility);
                setPage(0);
              }}
            >
              <option value="">{t('cardTags.visibility.any')}</option>
              {VISIBILITIES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.visibility.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.status.label')}</span>
          <span className="field">
            <select
              value={status}
              onChange={(event) => {
                setStatus(event.target.value as CanonicalTagStatus);
                setPage(0);
              }}
            >
              {STATUSES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.status.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <div className={styles.filterActions}>
          <button className="button primary" type="submit">
            {t('cardTags.search')}
          </button>
          <button className="button ghost" type="button" onClick={clearFilters}>
            {t('cardTags.clearFilters')}
          </button>
        </div>
      </form>

      {creating ? (
        <section className="panel panel-inner" aria-label={t('cardTags.vocabulary.createTitle')}>
          <h2 className={styles.sectionHeading}>{t('cardTags.vocabulary.createTitle')}</h2>
          <TagForm
            key="new"
            onCancel={() => setCreating(false)}
            onSaved={(saved) => {
              setCreating(false);
              setSelectedId(saved.id);
            }}
          />
        </section>
      ) : null}

      {list.isPending ? (
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      ) : list.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(list.error)}</FormAlert>
          <button className="button" type="button" onClick={() => list.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : items.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('cardTags.vocabulary.empty')}</p>
        </div>
      ) : (
        <div className={styles.split}>
          <div className={styles.listColumn}>
            <ul className={styles.list}>
              {items.map((tag) => (
                <li key={tag.id}>
                  <button
                    type="button"
                    className={`${styles.itemButton} ${
                      selectedId === tag.id ? styles.itemSelected : ''
                    }`}
                    aria-current={selectedId === tag.id ? 'true' : undefined}
                    onClick={() => setSelectedId(tag.id)}
                  >
                    <span className={styles.itemTitle}>
                      {tag.label}{' '}
                      <code className={styles.code}>{tag.tag_key}</code>
                    </span>
                    <span className={styles.itemMeta}>
                      <span className={styles.badge}>
                        {t(`cardTags.family.${tag.family}`)}
                      </span>
                      <span className={styles.badge}>
                        {t(`cardTags.visibility.${tag.visibility}`)}
                      </span>
                      <span className={styles.badge}>
                        {t(`cardTags.status.${tag.status}`)}
                      </span>
                      <span>v{tag.version}</span>
                      {tag.aliases.length > 0 ? (
                        <span>
                          {t('cardTags.vocabulary.aliasCount', { count: tag.aliases.length })}
                        </span>
                      ) : null}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
            {list.data && list.data.page_info.total_pages > 1 ? (
              <Pagination
                pageInfo={list.data.page_info}
                onPageChange={setPage}
                disabled={list.isFetching}
              />
            ) : null}
          </div>

          <aside className="panel panel-inner" aria-label={t('cardTags.vocabulary.detail')}>
            {!selectedId ? (
              <p className={styles.note}>{t('cardTags.vocabulary.selectHint')}</p>
            ) : detail.isPending ? (
              <p className={styles.note} role="status">
                {t('common.loading')}
              </p>
            ) : detail.isError ? (
              <div className={styles.state}>
                <FormAlert tone="error">{messageFor(detail.error)}</FormAlert>
                <button className="button" type="button" onClick={() => detail.refetch()}>
                  {t('common.retry')}
                </button>
              </div>
            ) : detail.data ? (
              <TagDetail tag={detail.data} onTagSelected={setSelectedId} />
            ) : null}
          </aside>
        </div>
      )}
    </div>
  );
}

function ProposalForm({
  onCancel,
  onSaved,
}: {
  onCancel: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const [proposedKey, setProposedKey] = useState('');
  const [label, setLabel] = useState('');
  const [definition, setDefinition] = useState('');
  const [family, setFamily] = useState<CanonicalTagFamily>('effect');
  const [visibility, setVisibility] = useState<CanonicalTagVisibility>('public');

  const save = useMutation({
    mutationFn: createCanonicalProposal,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
      onSaved();
    },
  });

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    save.mutate({
      proposed_key: proposedKey.trim(),
      label: label.trim(),
      definition: definition.trim(),
      family,
      visibility,
    });
  };

  return (
    <form className={styles.form} onSubmit={submit}>
      <div className={styles.formGrid}>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.proposals.proposedKey')}</span>
          <span className="field">
            <input
              value={proposedKey}
              onChange={(event) => setProposedKey(event.target.value)}
              pattern="[a-z0-9]+(-[a-z0-9]+)*"
              maxLength={100}
              required
            />
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.fields.family')}</span>
          <span className="field">
            <select
              value={family}
              onChange={(event) => setFamily(event.target.value as CanonicalTagFamily)}
            >
              {FAMILIES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.family.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.fields.visibility')}</span>
          <span className="field">
            <select
              value={visibility}
              onChange={(event) =>
                setVisibility(event.target.value as CanonicalTagVisibility)
              }
            >
              {VISIBILITIES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.visibility.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
      </div>
      <label className="filter-field">
        <span className="filter-label">{t('cardTags.fields.label')}</span>
        <span className="field">
          <input
            value={label}
            onChange={(event) => setLabel(event.target.value)}
            maxLength={200}
            required
          />
        </span>
      </label>
      <label className="filter-field">
        <span className="filter-label">{t('cardTags.fields.definition')}</span>
        <span className="field">
          <textarea
            value={definition}
            onChange={(event) => setDefinition(event.target.value)}
            rows={4}
            required
          />
        </span>
      </label>
      {save.isError ? <FormAlert tone="error">{messageFor(save.error)}</FormAlert> : null}
      <div className={styles.formActions}>
        <button
          className="button ghost"
          type="button"
          disabled={save.isPending}
          onClick={onCancel}
        >
          {t('common.cancel')}
        </button>
        <button className="button primary" type="submit" disabled={save.isPending}>
          {save.isPending ? t('cardTags.actions.creating') : t('cardTags.actions.create')}
        </button>
      </div>
    </form>
  );
}

function ProposalItem({ proposal }: { proposal: CanonicalTagProposal }) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const [rejecting, setRejecting] = useState(false);
  const [note, setNote] = useState('');
  const [merging, setMerging] = useState(false);
  const [target, setTarget] = useState('');
  const pending = proposal.status === 'pending';

  const approve = useMutation({
    mutationFn: () => approveCanonicalProposal(proposal.id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
    },
  });
  const reject = useMutation({
    mutationFn: () => rejectCanonicalProposal(proposal.id, note.trim()),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
      setRejecting(false);
    },
  });
  const merge = useMutation({
    mutationFn: () => mergeCanonicalProposal(proposal.id, target),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags'] });
      setMerging(false);
    },
  });
  const busy = approve.isPending || reject.isPending || merge.isPending;

  return (
    <li className={`panel panel-inner ${styles.proposal}`} data-testid="proposal-item">
      <div className={styles.detailHead}>
        <div>
          <h3>
            {proposal.label}{' '}
            <code className={styles.code}>{proposal.proposed_key}</code>
          </h3>
          <div className={styles.itemMeta}>
            <span className={styles.badge}>
              {t(`cardTags.family.${proposal.family}`)}
            </span>
            <span className={styles.badge}>
              {t(`cardTags.visibility.${proposal.visibility}`)}
            </span>
            <span className={styles.badge}>
              {t(`cardTags.proposals.statuses.${proposal.status}`)}
            </span>
          </div>
        </div>
      </div>
      <p className={styles.definitionText}>{proposal.definition}</p>
      <dl className={styles.facts}>
        <div>
          <dt>{t('cardTags.fields.label')}</dt>
          <dd>{proposal.label}</dd>
        </div>
        <div>
          <dt>{t('cardTags.proposals.createdBy')}</dt>
          <dd>{proposal.created_by}</dd>
        </div>
        <div>
          <dt>{t('cardTags.fields.createdAt')}</dt>
          <dd>{formatDateTime(proposal.created_at)}</dd>
        </div>
        {proposal.reviewed_by ? (
          <div>
            <dt>{t('cardTags.proposals.reviewedBy')}</dt>
            <dd>{proposal.reviewed_by}</dd>
          </div>
        ) : null}
        {proposal.reviewed_at ? (
          <div>
            <dt>{t('cardTags.fields.updatedAt')}</dt>
            <dd>{formatDateTime(proposal.reviewed_at)}</dd>
          </div>
        ) : null}
        {proposal.review_note ? (
          <div>
            <dt>{t('cardTags.proposals.reviewNote')}</dt>
            <dd>{proposal.review_note}</dd>
          </div>
        ) : null}
        {proposal.merged_into_tag_id ? (
          <div>
            <dt>{t('cardTags.proposals.mergedInto')}</dt>
            <dd>
              <code className={styles.code}>{proposal.merged_into_tag_id}</code>
            </dd>
          </div>
        ) : null}
      </dl>

      {pending ? (
        <>
          <div className={styles.actions}>
            <button
              className="button primary"
              type="button"
              disabled={busy}
              onClick={() => approve.mutate()}
            >
              {approve.isPending
                ? t('cardTags.proposals.approving')
                : t('cardTags.proposals.approve')}
            </button>
            <button
              className="button danger"
              type="button"
              aria-expanded={rejecting}
              disabled={busy}
              onClick={() => {
                setRejecting((current) => !current);
                setMerging(false);
              }}
            >
              {t('cardTags.proposals.reject')}
            </button>
            <button
              className="button"
              type="button"
              aria-expanded={merging}
              disabled={busy}
              onClick={() => {
                setMerging((current) => !current);
                setRejecting(false);
              }}
            >
              {t('cardTags.proposals.merge')}
            </button>
          </div>

          {rejecting ? (
            <form
              className={styles.subPanel}
              onSubmit={(event) => {
                event.preventDefault();
                if (note.trim()) reject.mutate();
              }}
            >
              <h4>{t('cardTags.proposals.rejectTitle')}</h4>
              <label className="filter-field">
                <span className="filter-label">{t('cardTags.proposals.rejectNote')}</span>
                <span className="field">
                  <textarea
                    value={note}
                    onChange={(event) => setNote(event.target.value)}
                    rows={3}
                    maxLength={1000}
                    required
                  />
                </span>
              </label>
              <div className={styles.formActions}>
                <button
                  className="button ghost"
                  type="button"
                  disabled={reject.isPending}
                  onClick={() => setRejecting(false)}
                >
                  {t('common.cancel')}
                </button>
                <button
                  className="button danger"
                  type="submit"
                  disabled={!note.trim() || reject.isPending}
                >
                  {reject.isPending
                    ? t('cardTags.proposals.rejecting')
                    : t('cardTags.proposals.confirmReject')}
                </button>
              </div>
            </form>
          ) : null}

          {merging ? (
            <div className={styles.subPanel}>
              <h4>{t('cardTags.proposals.mergeTitle')}</h4>
              <p className={styles.warningText}>{t('cardTags.proposals.mergeHelp')}</p>
              <TagPicker
                label={t('cardTags.merge.targetLabel')}
                searchLabel={t('cardTags.merge.targetSearch')}
                value={target}
                onChange={setTarget}
              />
              <div className={styles.formActions}>
                <button
                  className="button ghost"
                  type="button"
                  disabled={merge.isPending}
                  onClick={() => {
                    setMerging(false);
                    setTarget('');
                  }}
                >
                  {t('common.cancel')}
                </button>
                <button
                  className="button danger"
                  type="button"
                  disabled={!target || merge.isPending}
                  onClick={() => merge.mutate()}
                >
                  {merge.isPending
                    ? t('cardTags.merge.merging')
                    : t('cardTags.proposals.mergeConfirm')}
                </button>
              </div>
            </div>
          ) : null}

          {approve.isError ? (
            <FormAlert tone="error">{messageFor(approve.error)}</FormAlert>
          ) : null}
          {reject.isError ? (
            <FormAlert tone="error">{messageFor(reject.error)}</FormAlert>
          ) : null}
          {merge.isError ? <FormAlert tone="error">{messageFor(merge.error)}</FormAlert> : null}
        </>
      ) : null}
    </li>
  );
}

function ProposalsTab() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [status, setStatus] = useState<CanonicalTagProposalStatus>('pending');
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);

  const list = useQuery({
    queryKey: ['card-tags', 'proposals', status, page],
    queryFn: () =>
      listCanonicalProposals({ status, pageSize: PAGE_SIZE, pageNumber: page }),
    placeholderData: keepPreviousData,
  });
  const items = list.data?.items ?? [];

  return (
    <div className={styles.stack}>
      <div className={styles.toolbar}>
        <p className={styles.total}>
          {t('cardTags.total', { count: list.data?.total_count ?? 0 })}
        </p>
        <div className={styles.actions}>
          <label className="filter-field">
            <span className="filter-label">{t('cardTags.proposals.status')}</span>
            <span className="field">
              <select
                value={status}
                onChange={(event) => {
                  setStatus(event.target.value as CanonicalTagProposalStatus);
                  setPage(0);
                }}
              >
                {PROPOSAL_STATUSES.map((value) => (
                  <option key={value} value={value}>
                    {t(`cardTags.proposals.statuses.${value}`)}
                  </option>
                ))}
              </select>
            </span>
          </label>
          <button
            className="button primary"
            type="button"
            aria-expanded={creating}
            onClick={() => setCreating((current) => !current)}
          >
            {creating ? t('common.cancel') : t('cardTags.proposals.newProposal')}
          </button>
        </div>
      </div>

      {creating ? (
        <section className="panel panel-inner" aria-label={t('cardTags.proposals.createTitle')}>
          <h2 className={styles.sectionHeading}>{t('cardTags.proposals.createTitle')}</h2>
          <ProposalForm onCancel={() => setCreating(false)} onSaved={() => setCreating(false)} />
        </section>
      ) : null}

      {list.isPending ? (
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      ) : list.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(list.error)}</FormAlert>
          <button className="button" type="button" onClick={() => list.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : items.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('cardTags.proposals.empty')}</p>
        </div>
      ) : (
        <ul className={styles.list}>
          {items.map((proposal) => (
            <ProposalItem key={proposal.id} proposal={proposal} />
          ))}
        </ul>
      )}
      {list.data && list.data.page_info.total_pages > 1 ? (
        <Pagination
          pageInfo={list.data.page_info}
          onPageChange={setPage}
          disabled={list.isFetching}
        />
      ) : null}
    </div>
  );
}

function AssignmentForm({
  initial,
  header,
  submitLabel,
  pendingLabel,
  pending,
  error,
  submitDisabled = false,
  onSubmit,
  onCancel,
}: {
  initial?: Pick<CanonicalCardTagAssignment, 'intensity' | 'confidence' | 'evidence'>;
  header?: ReactNode;
  submitLabel: string;
  pendingLabel: string;
  pending: boolean;
  error: unknown;
  submitDisabled?: boolean;
  onSubmit: (body: CanonicalCardTagAssignmentRequest) => void;
  onCancel?: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [intensity, setIntensity] = useState<CanonicalTagIntensity>(
    initial?.intensity ?? 'medium',
  );
  const [confidence, setConfidence] = useState<CanonicalTagConfidence>(
    initial?.confidence ?? 'high',
  );
  const [evidence, setEvidence] = useState(initial?.evidence ?? '');

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    onSubmit({ intensity, confidence, evidence: evidence.trim() });
  };

  return (
    <form className={styles.form} onSubmit={submit}>
      {header}
      <div className={styles.formGrid}>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.intensity.label')}</span>
          <span className="field">
            <select
              value={intensity}
              onChange={(event) =>
                setIntensity(event.target.value as CanonicalTagIntensity)
              }
            >
              {INTENSITIES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.intensity.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.confidence.label')}</span>
          <span className="field">
            <select
              value={confidence}
              onChange={(event) =>
                setConfidence(event.target.value as CanonicalTagConfidence)
              }
            >
              {CONFIDENCES.map((value) => (
                <option key={value} value={value}>
                  {t(`cardTags.confidence.${value}`)}
                </option>
              ))}
            </select>
          </span>
        </label>
      </div>
      <label className="filter-field">
        <span className="filter-label">{t('cardTags.assignments.evidenceLabel')}</span>
        <span className="field">
          <textarea
            value={evidence}
            onChange={(event) => setEvidence(event.target.value)}
            rows={3}
            maxLength={4000}
            placeholder={t('cardTags.assignments.evidencePlaceholder')}
          />
        </span>
      </label>
      {error != null ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}
      <div className={styles.formActions}>
        {onCancel ? (
          <button
            className="button ghost"
            type="button"
            disabled={pending}
            onClick={onCancel}
          >
            {t('common.cancel')}
          </button>
        ) : null}
        <button
          className="button primary"
          type="submit"
          disabled={pending || submitDisabled}
        >
          {pending ? pendingLabel : submitLabel}
        </button>
      </div>
    </form>
  );
}

function AddAssignmentForm({
  cardId,
  onCancel,
}: {
  cardId: number;
  onCancel: () => void;
}) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [tagId, setTagId] = useState('');
  const add = useMutation({
    mutationFn: (body: CanonicalCardTagAssignmentRequest) =>
      upsertCanonicalCardTagAssignment(cardId, tagId, body),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags', 'assignments', cardId] });
      onCancel();
    },
  });

  return (
    <AssignmentForm
      key={cardId}
      header={
        <TagPicker
          label={t('cardTags.assignments.tagLabel')}
          searchLabel={t('cardTags.merge.targetSearch')}
          value={tagId}
          onChange={setTagId}
        />
      }
      submitLabel={t('cardTags.assignments.addSubmit')}
      pendingLabel={t('cardTags.assignments.adding')}
      pending={add.isPending}
      error={add.isError ? add.error : null}
      submitDisabled={!tagId}
      onSubmit={(body) => add.mutate(body)}
      onCancel={onCancel}
    />
  );
}

function AssignmentItem({
  cardId,
  assignment,
}: {
  cardId: number;
  assignment: CanonicalCardTagAssignment;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);
  const [removing, setRemoving] = useState(false);

  const save = useMutation({
    mutationFn: (body: CanonicalCardTagAssignmentRequest) =>
      upsertCanonicalCardTagAssignment(cardId, assignment.tag_id, body),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags', 'assignments', cardId] });
      setEditing(false);
    },
  });
  const remove = useMutation({
    mutationFn: () => deleteCanonicalCardTagAssignment(cardId, assignment.tag_id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['card-tags', 'assignments', cardId] });
      setRemoving(false);
    },
  });

  return (
    <li className={`panel panel-inner ${styles.assignment}`} data-testid="assignment-item">
      <div className={styles.assignmentHead}>
        <div>
          <h3>
            <code className={styles.code}>{assignment.tag_key}</code>
          </h3>
          <div className={styles.itemMeta}>
            <span className={styles.badge}>
              {t(`cardTags.intensity.${assignment.intensity}`)}
            </span>
            <span className={styles.badge}>
              {t(`cardTags.confidence.${assignment.confidence}`)}
            </span>
            <span className={styles.badge}>
              {t(`cardTags.assignments.sourceTypes.${assignment.source}`)}
            </span>
            <span className={styles.badge}>
              {assignment.is_locked
                ? t('cardTags.assignments.locked')
                : t('cardTags.assignments.unlocked')}
            </span>
          </div>
        </div>
        <div className={styles.actions}>
          <button
            className="button ghost"
            type="button"
            aria-expanded={editing}
            onClick={() => setEditing((current) => !current)}
          >
            {editing ? t('common.cancel') : t('cardTags.assignments.correct')}
          </button>
          <button
            className="button danger"
            type="button"
            aria-expanded={removing}
            onClick={() => setRemoving((current) => !current)}
          >
            {t('cardTags.assignments.remove')}
          </button>
        </div>
      </div>

      <dl className={styles.facts}>
        <div>
          <dt>{t('cardTags.intensity.label')}</dt>
          <dd>{t(`cardTags.intensity.${assignment.intensity}`)}</dd>
        </div>
        <div>
          <dt>{t('cardTags.confidence.label')}</dt>
          <dd>{t(`cardTags.confidence.${assignment.confidence}`)}</dd>
        </div>
        <div>
          <dt>{t('cardTags.assignments.source')}</dt>
          <dd>{t(`cardTags.assignments.sourceTypes.${assignment.source}`)}</dd>
        </div>
        <div>
          <dt>{t('cardTags.assignments.vocabularyVersion')}</dt>
          <dd>v{assignment.vocabulary_version}</dd>
        </div>
        {assignment.model_version ? (
          <div>
            <dt>{t('cardTags.assignments.modelVersion')}</dt>
            <dd>{assignment.model_version}</dd>
          </div>
        ) : null}
        {assignment.playbook_version ? (
          <div>
            <dt>{t('cardTags.assignments.playbookVersion')}</dt>
            <dd>{assignment.playbook_version}</dd>
          </div>
        ) : null}
        <div>
          <dt>{t('cardTags.fields.createdBy')}</dt>
          <dd>{assignment.created_by}</dd>
        </div>
        <div>
          <dt>{t('cardTags.fields.updatedBy')}</dt>
          <dd>{assignment.updated_by}</dd>
        </div>
        <div>
          <dt>{t('cardTags.fields.updatedAt')}</dt>
          <dd>{formatDateTime(assignment.updated_at)}</dd>
        </div>
      </dl>

      <div className={styles.evidenceBlock}>
        <h4>{t('cardTags.assignments.evidenceLabel')}</h4>
        <p className={styles.evidenceText}>
          {assignment.evidence?.trim()
            ? assignment.evidence
            : t('cardTags.assignments.noEvidence')}
        </p>
      </div>

      {editing ? (
        <AssignmentForm
          initial={assignment}
          submitLabel={t('cardTags.assignments.save')}
          pendingLabel={t('cardTags.assignments.saving')}
          pending={save.isPending}
          error={save.isError ? save.error : null}
          onSubmit={(body) => save.mutate(body)}
          onCancel={() => setEditing(false)}
        />
      ) : null}

      {removing ? (
        <div className={styles.confirmRow}>
          <p className={styles.warningText}>
            {t('cardTags.assignments.removeConfirm', { tag: assignment.tag_key })}
          </p>
          {remove.isError ? (
            <FormAlert tone="error">{messageFor(remove.error)}</FormAlert>
          ) : null}
          <div className={styles.formActions}>
            <button
              className="button ghost"
              type="button"
              disabled={remove.isPending}
              onClick={() => setRemoving(false)}
            >
              {t('common.cancel')}
            </button>
            <button
              className="button danger"
              type="button"
              disabled={remove.isPending}
              onClick={() => remove.mutate()}
            >
              {remove.isPending
                ? t('cardTags.assignments.removing')
                : t('cardTags.assignments.confirmRemove')}
            </button>
          </div>
        </div>
      ) : null}
    </li>
  );
}

function AssignmentsTab() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [draftCardId, setDraftCardId] = useState('');
  const [cardId, setCardId] = useState<number | null>(null);
  const [inputError, setInputError] = useState(false);
  const [filter, setFilter] = useState<AssignmentFilter>('all');
  const [adding, setAdding] = useState(false);

  const query = useQuery({
    queryKey: ['card-tags', 'assignments', cardId],
    queryFn: () => getCanonicalCardTagAssignments(cardId as number),
    enabled: cardId != null,
  });

  const submitCard = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const parsed = Number(draftCardId.trim());
    if (!Number.isInteger(parsed) || parsed < 1) {
      setInputError(true);
      return;
    }
    setInputError(false);
    setCardId(parsed);
    setFilter('all');
    setAdding(false);
  };

  const data = query.data;
  const filtered = (data?.assignments ?? []).filter((assignment) => {
    if (filter === 'low') return assignment.confidence === 'low';
    if (filter === 'automated') {
      return (
        assignment.source === 'heuristic' ||
        assignment.source === 'ai_text' ||
        assignment.source === 'ai_vision'
      );
    }
    if (filter === 'unlocked') return !assignment.is_locked;
    return true;
  });

  return (
    <div className={styles.stack}>
      <form className={styles.filters} onSubmit={submitCard}>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.assignments.cardId')}</span>
          <span className="field">
            <input
              type="text"
              inputMode="numeric"
              value={draftCardId}
              onChange={(event) => setDraftCardId(event.target.value)}
              placeholder={t('cardTags.assignments.cardIdPlaceholder')}
            />
          </span>
        </label>
        <div className={styles.filterActions}>
          <button className="button primary" type="submit">
            {t('cardTags.assignments.load')}
          </button>
        </div>
      </form>
      {inputError ? (
        <FormAlert tone="error">{t('cardTags.assignments.invalidCardId')}</FormAlert>
      ) : null}

      {cardId == null ? (
        <div className="panel panel-inner">
          <p className="lede">{t('cardTags.assignments.noCard')}</p>
        </div>
      ) : query.isPending ? (
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      ) : query.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(query.error)}</FormAlert>
          <button className="button" type="button" onClick={() => query.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : data ? (
        <>
          <div className={styles.toolbar}>
            <div>
              <h2 className={styles.sectionHeading}>
                {t('cardTags.assignments.cardHeading', { id: data.card_id })}
              </h2>
              <p className={styles.note}>
                {data.oracle_id
                  ? t('cardTags.assignments.oracleId', { id: data.oracle_id })
                  : t('cardTags.assignments.fallbackNote')}
              </p>
            </div>
            <div className={styles.actions}>
              <label className="filter-field">
                <span className="filter-label">{t('cardTags.assignments.filterLabel')}</span>
                <span className="field">
                  <select
                    value={filter}
                    onChange={(event) =>
                      setFilter(event.target.value as AssignmentFilter)
                    }
                  >
                    <option value="all">{t('cardTags.assignments.filter.all')}</option>
                    <option value="low">{t('cardTags.assignments.filter.low')}</option>
                    <option value="automated">
                      {t('cardTags.assignments.filter.automated')}
                    </option>
                    <option value="unlocked">
                      {t('cardTags.assignments.filter.unlocked')}
                    </option>
                  </select>
                </span>
              </label>
              <button
                className="button primary"
                type="button"
                aria-expanded={adding}
                onClick={() => setAdding((current) => !current)}
              >
                {adding ? t('common.cancel') : t('cardTags.assignments.addTag')}
              </button>
            </div>
          </div>

          {adding ? (
            <section className="panel panel-inner" aria-label={t('cardTags.assignments.addTitle')}>
              <h3 className={styles.sectionHeading}>{t('cardTags.assignments.addTitle')}</h3>
              <AddAssignmentForm cardId={cardId} onCancel={() => setAdding(false)} />
            </section>
          ) : null}

          {filtered.length === 0 ? (
            <div className="panel panel-inner">
              <p className="lede">
                {data.assignments.length === 0
                  ? t('cardTags.assignments.empty')
                  : t('cardTags.assignments.noMatches')}
              </p>
            </div>
          ) : (
            <ul className={styles.list}>
              {filtered.map((assignment) => (
                <AssignmentItem
                  key={assignment.assignment_id}
                  cardId={cardId}
                  assignment={assignment}
                />
              ))}
            </ul>
          )}
        </>
      ) : null}
    </div>
  );
}

function AuditTab() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [draftTarget, setDraftTarget] = useState('');
  const [targetId, setTargetId] = useState('');
  const [page, setPage] = useState(0);

  const list = useQuery({
    queryKey: ['card-tags', 'audit', targetId, page],
    queryFn: () =>
      listCanonicalCardTagAudit({
        targetId: targetId || undefined,
        pageSize: PAGE_SIZE,
        pageNumber: page,
      }),
    placeholderData: keepPreviousData,
  });
  const items = list.data?.items ?? [];

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setTargetId(draftTarget.trim());
    setPage(0);
  };

  return (
    <div className={styles.stack}>
      <form className={styles.filters} onSubmit={submit}>
        <label className="filter-field">
          <span className="filter-label">{t('cardTags.audit.targetLabel')}</span>
          <span className="field">
            <input
              type="search"
              value={draftTarget}
              onChange={(event) => setDraftTarget(event.target.value)}
              placeholder={t('cardTags.audit.targetPlaceholder')}
            />
          </span>
        </label>
        <div className={styles.filterActions}>
          <button className="button primary" type="submit">
            {t('cardTags.audit.apply')}
          </button>
          <button
            className="button ghost"
            type="button"
            onClick={() => {
              setDraftTarget('');
              setTargetId('');
              setPage(0);
            }}
          >
            {t('cardTags.clearFilters')}
          </button>
        </div>
      </form>

      {list.isPending ? (
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      ) : list.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(list.error)}</FormAlert>
          <button className="button" type="button" onClick={() => list.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : items.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('cardTags.audit.empty')}</p>
        </div>
      ) : (
        <ul className={styles.list}>
          {items.map((event) => (
            <li key={event.id} className={`panel panel-inner ${styles.auditItem}`}>
              <div className={styles.itemMeta}>
                <strong>
                  {t(`cardTags.audit.actions.${event.action}`, { defaultValue: event.action })}
                </strong>
                <span className={styles.badge}>
                  {t(`cardTags.audit.targetTypes.${event.target_type}`)}
                </span>
                <span>{formatDateTime(event.created_at)}</span>
              </div>
              <dl className={styles.facts}>
                <div>
                  <dt>{t('cardTags.audit.actor')}</dt>
                  <dd>{event.actor}</dd>
                </div>
                <div>
                  <dt>{t('cardTags.audit.target')}</dt>
                  <dd>
                    <code className={styles.code}>{event.target_id}</code>
                  </dd>
                </div>
              </dl>
              <details className={styles.details}>
                <summary>{t('cardTags.audit.details')}</summary>
                <pre className={styles.json}>{JSON.stringify(event.details, null, 2)}</pre>
              </details>
            </li>
          ))}
        </ul>
      )}
      {list.data && list.data.page_info.total_pages > 1 ? (
        <Pagination
          pageInfo={list.data.page_info}
          onPageChange={setPage}
          disabled={list.isFetching}
        />
      ) : null}
    </div>
  );
}

function RecommendationItem({
  recommendation,
  tag,
  conflictPending,
  detailError,
  onRetryDetail,
  onReviewed,
}: {
  recommendation: TaggingRecommendation;
  tag?: CanonicalTag;
  conflictPending: boolean;
  detailError: unknown;
  onRetryDetail: () => void;
  onReviewed: (outcome: 'approved' | 'rejected') => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const [rejecting, setRejecting] = useState(false);
  const [reviewed, setReviewed] = useState(false);
  const [note, setNote] = useState('');
  const pending = recommendation.status === 'pending';

  const refreshReviewData = () => {
    void queryClient.invalidateQueries({ queryKey: ['card-tags', 'recommendations'] });
    void queryClient.invalidateQueries({
      queryKey: ['card-tags', 'recommendation', recommendation.id],
    });
    void queryClient.invalidateQueries({ queryKey: ['card-tags', 'assignments'] });
    void queryClient.invalidateQueries({ queryKey: ['card-tags', 'audit'] });
  };

  // The list view does not compute assignment_conflict; the detail endpoint is authoritative.
  const approve = useMutation({
    mutationFn: () => approveTaggingRecommendation(recommendation.id),
    onSuccess: () => {
      setReviewed(true);
      onReviewed('approved');
      refreshReviewData();
    },
    onError: refreshReviewData,
  });
  const reject = useMutation({
    mutationFn: () => rejectTaggingRecommendation(recommendation.id, note),
    onSuccess: () => {
      setReviewed(true);
      setRejecting(false);
      setNote('');
      onReviewed('rejected');
      refreshReviewData();
    },
    onError: refreshReviewData,
  });
  const busy = approve.isPending || reject.isPending || reviewed;
  const conflictUnresolved = conflictPending || detailError != null;
  const identity = recommendation.oracle_id
    ? t('cardTags.recommendations.identity.oracle', { id: recommendation.oracle_id })
    : recommendation.fallback_card_id != null
      ? t('cardTags.recommendations.identity.fallback', {
          id: recommendation.fallback_card_id,
        })
      : t('cardTags.recommendations.identity.unknown');

  return (
    <li className={`panel panel-inner ${styles.proposal}`} data-testid="recommendation-item">
      <div className={styles.detailHead}>
        <div>
          <h3>
            {tag ? (
              <>
                {tag.label} <code className={styles.code}>{tag.tag_key}</code>
              </>
            ) : (
              <code className={styles.code}>{recommendation.tag_id}</code>
            )}
          </h3>
          <div className={styles.itemMeta}>
            {tag ? (
              <span className={styles.badge}>{t(`cardTags.family.${tag.family}`)}</span>
            ) : null}
            <span className={styles.badge}>
              {t(`cardTags.intensity.${recommendation.intensity}`)}
            </span>
            <span className={styles.badge}>
              {t(`cardTags.confidence.${recommendation.confidence}`)}
            </span>
            <span className={styles.badge}>
              {t(`cardTags.recommendations.statuses.${recommendation.status}`)}
            </span>
          </div>
        </div>
      </div>
      <p className={styles.note}>{identity}</p>
      <dl className={styles.facts}>
        <div>
          <dt>{t('cardTags.recommendations.run')}</dt>
          <dd>
            <code className={styles.code}>{recommendation.run_id}</code>
          </dd>
        </div>
        <div>
          <dt>{t('cardTags.recommendations.createdAt')}</dt>
          <dd>{formatDateTime(recommendation.created_at)}</dd>
        </div>
        {recommendation.reviewed_by ? (
          <div>
            <dt>{t('cardTags.recommendations.reviewedBy')}</dt>
            <dd>{recommendation.reviewed_by}</dd>
          </div>
        ) : null}
        {recommendation.reviewed_at ? (
          <div>
            <dt>{t('cardTags.recommendations.reviewedAt')}</dt>
            <dd>{formatDateTime(recommendation.reviewed_at)}</dd>
          </div>
        ) : null}
        {recommendation.review_note ? (
          <div>
            <dt>{t('cardTags.recommendations.reviewNote')}</dt>
            <dd>{recommendation.review_note}</dd>
          </div>
        ) : null}
      </dl>
      <div className={styles.evidenceBlock}>
        <h4>{t('cardTags.recommendations.evidence')}</h4>
        <p className={styles.evidenceText}>{recommendation.evidence}</p>
      </div>
      {recommendation.assignment_conflict ? (
        <FormAlert tone="warning">{t('cardTags.recommendations.conflict')}</FormAlert>
      ) : null}
      {conflictPending ? (
        <p className={styles.note} role="status">
          {t('cardTags.recommendations.checkingConflict')}
        </p>
      ) : null}
      {detailError != null ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(detailError)}</FormAlert>
          <button className="button" type="button" onClick={onRetryDetail}>
            {t('common.retry')}
          </button>
        </div>
      ) : null}
      {pending ? (
        <>
          <div className={styles.actions}>
            <button
              className="button primary"
              type="button"
              disabled={busy || recommendation.assignment_conflict || conflictUnresolved}
              onClick={() => approve.mutate()}
            >
              {approve.isPending
                ? t('cardTags.recommendations.approving')
                : t('cardTags.recommendations.approve')}
            </button>
            <button
              className="button danger"
              type="button"
              aria-expanded={rejecting}
              disabled={busy}
              onClick={() => setRejecting((current) => !current)}
            >
              {t('cardTags.recommendations.reject')}
            </button>
          </div>
          {approve.isError ? (
            <FormAlert tone="error">{messageFor(approve.error)}</FormAlert>
          ) : null}
          {rejecting ? (
            <form
              className={styles.subPanel}
              onSubmit={(event) => {
                event.preventDefault();
                if (!busy) reject.mutate();
              }}
            >
              <h4>{t('cardTags.recommendations.rejectTitle')}</h4>
              <label className="filter-field">
                <span className="filter-label">{t('cardTags.recommendations.rejectNote')}</span>
                <span className="field">
                  <textarea
                    value={note}
                    onChange={(event) => setNote(event.target.value)}
                    rows={3}
                    maxLength={500}
                    placeholder={t('cardTags.recommendations.rejectNotePlaceholder')}
                  />
                </span>
              </label>
              <div className={styles.formActions}>
                <button
                  className="button ghost"
                  type="button"
                  disabled={busy}
                  onClick={() => setRejecting(false)}
                >
                  {t('common.cancel')}
                </button>
                <button className="button danger" type="submit" disabled={busy}>
                  {reject.isPending
                    ? t('cardTags.recommendations.rejecting')
                    : t('cardTags.recommendations.confirmReject')}
                </button>
              </div>
            </form>
          ) : null}
          {reject.isError ? (
            <FormAlert tone="error">{messageFor(reject.error)}</FormAlert>
          ) : null}
        </>
      ) : null}
    </li>
  );
}

function RecommendationsTab() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [status, setStatus] = useState<TaggingRecommendationStatus>('pending');
  const [confidence, setConfidence] = useState<'' | CanonicalTagConfidence>('');
  const [page, setPage] = useState(0);
  const [feedback, setFeedback] = useState<'approved' | 'rejected' | null>(null);

  const list = useQuery({
    queryKey: ['card-tags', 'recommendations', status, confidence, page],
    queryFn: () =>
      listTaggingRecommendations({
        status,
        confidence: confidence || undefined,
        pageSize: PAGE_SIZE,
        pageNumber: page,
      }),
    placeholderData: keepPreviousData,
  });
  const tagOptions = useQuery({
    queryKey: ['card-tags', 'recommendation-tags'],
    queryFn: () => listCanonicalTags({ status: 'active', pageSize: 100 }),
    staleTime: 5 * 60_000,
  });
  const items = list.data?.items ?? [];
  const detailQueries = useQueries({
    queries: items.map((item) => ({
      queryKey: ['card-tags', 'recommendation', item.id],
      queryFn: () => getTaggingRecommendation(item.id),
      enabled: item.status === 'pending' && !item.assignment_conflict,
      staleTime: 15_000,
    })),
  });
  const tagById = new Map((tagOptions.data?.items ?? []).map((tag) => [tag.id, tag]));
  const missingTagIds = tagOptions.isSuccess
    ? [...new Set(items.map((item) => item.tag_id))].filter((tagId) => !tagById.has(tagId))
    : [];
  const missingTagQueries = useQueries({
    queries: missingTagIds.map((tagId) => ({
      queryKey: ['card-tags', 'tag', tagId],
      queryFn: () => getCanonicalTag(tagId),
      staleTime: 5 * 60_000,
    })),
  });
  missingTagIds.forEach((tagId, index) => {
    const tag = missingTagQueries[index]?.data;
    if (tag) tagById.set(tagId, tag);
  });

  const changeStatus = (value: TaggingRecommendationStatus) => {
    setStatus(value);
    setPage(0);
    setFeedback(null);
  };

  return (
    <div className={styles.stack}>
      <div className={styles.toolbar}>
        <p className={styles.total}>
          {t('cardTags.recommendations.total', { count: list.data?.total_count ?? 0 })}
        </p>
        <div className={styles.actions}>
          <label className="filter-field">
            <span className="filter-label">{t('cardTags.recommendations.statusFilter')}</span>
            <span className="field">
              <select
                value={status}
                onChange={(event) =>
                  changeStatus(event.target.value as TaggingRecommendationStatus)
                }
              >
                {RECOMMENDATION_STATUSES.map((value) => (
                  <option key={value} value={value}>
                    {t(`cardTags.recommendations.statuses.${value}`)}
                  </option>
                ))}
              </select>
            </span>
          </label>
          <label className="filter-field">
            <span className="filter-label">{t('cardTags.recommendations.confidenceFilter')}</span>
            <span className="field">
              <select
                value={confidence}
                onChange={(event) => {
                  setConfidence(event.target.value as '' | CanonicalTagConfidence);
                  setPage(0);
                  setFeedback(null);
                }}
              >
                <option value="">{t('cardTags.recommendations.confidenceAny')}</option>
                {CONFIDENCES.map((value) => (
                  <option key={value} value={value}>
                    {t(`cardTags.confidence.${value}`)}
                  </option>
                ))}
              </select>
            </span>
          </label>
        </div>
      </div>

      {feedback ? (
        <FormAlert tone="success">{t(`cardTags.recommendations.${feedback}`)}</FormAlert>
      ) : null}

      {list.isPending ? (
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      ) : list.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(list.error)}</FormAlert>
          <button className="button" type="button" onClick={() => list.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : items.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('cardTags.recommendations.empty')}</p>
        </div>
      ) : (
        <ul className={styles.list}>
          {items.map((item, index) => {
            const detail = detailQueries[index];
            const needsDetail = item.status === 'pending' && !item.assignment_conflict;
            return (
              <RecommendationItem
                key={item.id}
                recommendation={detail?.data ?? item}
                tag={tagById.get(item.tag_id)}
                conflictPending={needsDetail && detail?.isPending === true}
                detailError={needsDetail && detail?.isError ? detail.error : null}
                onRetryDetail={() => {
                  void detail?.refetch();
                }}
                onReviewed={setFeedback}
              />
            );
          })}
        </ul>
      )}
      {list.data && list.data.page_info.total_pages > 1 ? (
        <Pagination
          pageInfo={list.data.page_info}
          onPageChange={(next) => {
            setPage(next);
            setFeedback(null);
          }}
          disabled={list.isFetching}
        />
      ) : null}
    </div>
  );
}

function VocabularyGapItem({ gap }: { gap: TaggingVocabularyGap }) {
  const { t } = useTranslation();
  const identity = gap.oracle_id
    ? t('cardTags.gaps.oracle', { id: gap.oracle_id })
    : gap.fallback_card_id != null
      ? t('cardTags.gaps.fallback', { id: gap.fallback_card_id })
      : t('cardTags.gaps.unknown');

  return (
    <li className={`panel panel-inner ${styles.auditItem}`} data-testid="vocabulary-gap-item">
      <h3>
        {gap.suggested_key ? (
          <code className={styles.code}>{gap.suggested_key}</code>
        ) : (
          <span>{t('cardTags.gaps.noSuggestedKey')}</span>
        )}
      </h3>
      <dl className={styles.facts}>
        <div>
          <dt>{t('cardTags.gaps.suggestedKey')}</dt>
          <dd>
            {gap.suggested_key ? (
              <code className={styles.code}>{gap.suggested_key}</code>
            ) : (
              t('cardTags.gaps.noSuggestedKey')
            )}
          </dd>
        </div>
        <div>
          <dt>{t('cardTags.gaps.identity')}</dt>
          <dd>{identity}</dd>
        </div>
        <div>
          <dt>{t('cardTags.gaps.run')}</dt>
          <dd>
            <code className={styles.code}>{gap.run_id}</code>
          </dd>
        </div>
        <div>
          <dt>{t('cardTags.gaps.createdAt')}</dt>
          <dd>{formatDateTime(gap.created_at)}</dd>
        </div>
      </dl>
      <div className={styles.definitionBlock}>
        <h4>{t('cardTags.gaps.explanation')}</h4>
        <p className={styles.definitionText}>{gap.explanation}</p>
      </div>
    </li>
  );
}

function VocabularyGapsTab() {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const [page, setPage] = useState(0);

  const list = useQuery({
    queryKey: ['card-tags', 'vocabulary-gaps', page],
    queryFn: () =>
      listTaggingVocabularyGaps({ pageSize: PAGE_SIZE, pageNumber: page }),
    placeholderData: keepPreviousData,
  });
  const items = list.data?.items ?? [];

  return (
    <div className={styles.stack}>
      <p className={styles.total}>
        {t('cardTags.gaps.total', { count: list.data?.total_count ?? 0 })}
      </p>
      <FormAlert tone="warning">{t('cardTags.gaps.notice')}</FormAlert>
      {list.isPending ? (
        <p className={styles.note} role="status">
          {t('common.loading')}
        </p>
      ) : list.isError ? (
        <div className={styles.state}>
          <FormAlert tone="error">{messageFor(list.error)}</FormAlert>
          <button className="button" type="button" onClick={() => list.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      ) : items.length === 0 ? (
        <div className="panel panel-inner">
          <p className="lede">{t('cardTags.gaps.empty')}</p>
        </div>
      ) : (
        <ul className={styles.list}>
          {items.map((gap) => (
            <VocabularyGapItem key={gap.id} gap={gap} />
          ))}
        </ul>
      )}
      {list.data && list.data.page_info.total_pages > 1 ? (
        <Pagination
          pageInfo={list.data.page_info}
          onPageChange={setPage}
          disabled={list.isFetching}
        />
      ) : null}
    </div>
  );
}

function CardTagsAdmin() {
  const { t } = useTranslation();
  const tabsId = useId();
  const [tab, setTab] = useState<TabKey>('vocabulary');
  const tabRefs = useRef<Record<TabKey, HTMLButtonElement | null>>({
    vocabulary: null,
    proposals: null,
    assignments: null,
    recommendations: null,
    gaps: null,
    audit: null,
  });

  const selectTab = (next: TabKey) => {
    setTab(next);
    tabRefs.current[next]?.focus();
  };

  const onTabKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const index = TABS.indexOf(tab);
    if (event.key === 'ArrowRight') {
      event.preventDefault();
      selectTab(TABS[(index + 1) % TABS.length]);
    } else if (event.key === 'ArrowLeft') {
      event.preventDefault();
      selectTab(TABS[(index - 1 + TABS.length) % TABS.length]);
    } else if (event.key === 'Home') {
      event.preventDefault();
      selectTab(TABS[0]);
    } else if (event.key === 'End') {
      event.preventDefault();
      selectTab(TABS[TABS.length - 1]);
    }
  };

  return (
    <section className={`page ${styles.page}`}>
      <h1 className="sr-only">{t('cardTags.title')}</h1>
      <div
        className={styles.tabs}
        role="tablist"
        aria-label={t('cardTags.tabsLabel')}
        onKeyDown={onTabKeyDown}
      >
        {TABS.map((key) => (
          <button
            key={key}
            ref={(element) => {
              tabRefs.current[key] = element;
            }}
            id={`${tabsId}-tab-${key}`}
            type="button"
            role="tab"
            aria-selected={tab === key}
            aria-controls={tab === key ? `${tabsId}-panel-${key}` : undefined}
            tabIndex={tab === key ? 0 : -1}
            onClick={() => setTab(key)}
          >
            {t(`cardTags.tabs.${key}`)}
          </button>
        ))}
      </div>
      <div
        className={styles.panel}
        id={`${tabsId}-panel-${tab}`}
        role="tabpanel"
        aria-labelledby={`${tabsId}-tab-${tab}`}
        tabIndex={0}
      >
        {tab === 'vocabulary' ? <VocabularyTab /> : null}
        {tab === 'proposals' ? <ProposalsTab /> : null}
        {tab === 'assignments' ? <AssignmentsTab /> : null}
        {tab === 'recommendations' ? <RecommendationsTab /> : null}
        {tab === 'gaps' ? <VocabularyGapsTab /> : null}
        {tab === 'audit' ? <AuditTab /> : null}
      </div>
    </section>
  );
}

export function CardTagsPage() {
  const { status, user } = useSession();

  if (status === 'loading') return null;
  if (user?.role !== 'ADMIN') return <Navigate to="/decks" replace />;

  return <CardTagsAdmin />;
}
