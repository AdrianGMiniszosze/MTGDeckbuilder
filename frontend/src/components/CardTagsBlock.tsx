import { useEffect, useId, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { getCardTags, type PublicCanonicalCardTag } from '../api/cards';
import { FormAlert } from './FormAlert';
import styles from './CardTagsBlock.module.css';

const INTENSITY_RANK: Record<PublicCanonicalCardTag['intensity'], number> = {
  strong: 0,
  medium: 1,
  weak: 2,
};

const INTENSITY_BARS: Record<PublicCanonicalCardTag['intensity'], number> = {
  strong: 3,
  medium: 2,
  weak: 1,
};

function tagLabel(tag: PublicCanonicalCardTag, language: string): string {
  return language.toLowerCase().startsWith('es') ? tag.label_es : tag.label_en;
}

function TagItem({ tag, language }: { tag: PublicCanonicalCardTag; language: string }) {
  const { t } = useTranslation();
  const bars = INTENSITY_BARS[tag.intensity];
  return (
    <li className={styles.tag} data-testid="card-tag-item" data-tag-key={tag.key}>
      <span className={styles.label}>{tagLabel(tag, language)}</span>
      <span className={styles.intensity} data-intensity={tag.intensity}>
        <span className="sr-only">{t('cardTagsPublic.intensityLabel')}: </span>
        <span className={styles.meter} aria-hidden="true">
          {[0, 1, 2].map((index) => (
            <span
              key={index}
              className={index < bars ? styles.barOn : styles.barOff}
            />
          ))}
        </span>
        <span>{t(`cardTags.intensity.${tag.intensity}`)}</span>
      </span>
    </li>
  );
}

/**
 * Public canonical tags for a card. Only effect tags that are marked public
 * are exposed by the API; this component never asks for internal metadata.
 */
export function CardTagsBlock({
  cardId,
  identity,
}: {
  cardId: number;
  identity: string | number;
}) {
  const { t, i18n } = useTranslation();
  const headingId = useId();
  const listId = useId();
  const [expanded, setExpanded] = useState(false);
  const tags = useQuery({
    queryKey: ['card', identity, 'tags'],
    queryFn: () => getCardTags(cardId),
    enabled: cardId > 0,
  });

  useEffect(() => {
    setExpanded(false);
  }, [identity]);

  if (tags.isPending) {
    return (
      <section
        className={styles.section}
        aria-labelledby={`${headingId}-loading`}
        aria-busy="true"
        data-testid="card-tags-loading"
      >
        <h2 className={styles.title} id={`${headingId}-loading`}>
          <span className="sr-only">{t('cardTagsPublic.title')}</span>
          <span className={`${styles.titleLine} ${styles.skeleton}`} aria-hidden="true" />
        </h2>
        <div className={styles.loadingRow} aria-hidden="true">
          <span className={`${styles.loadingChip} ${styles.skeleton}`} />
          <span className={`${styles.loadingChip} ${styles.skeleton}`} />
          <span className={`${styles.loadingChip} ${styles.skeleton}`} />
        </div>
        <span className="sr-only" role="status">
          {t('cardTagsPublic.loading')}
        </span>
      </section>
    );
  }

  if (tags.isError) {
    return (
      <section
        className={styles.section}
        aria-labelledby={headingId}
        data-testid="card-tags-error"
      >
        <h2 className={styles.title} id={headingId}>
          {t('cardTagsPublic.title')}
        </h2>
        <div className={styles.error}>
          <FormAlert tone="error">{t('cardTagsPublic.loadError')}</FormAlert>
          <button className="button" type="button" onClick={() => tags.refetch()}>
            {t('common.retry')}
          </button>
        </div>
      </section>
    );
  }

  const data = Array.isArray(tags.data) ? tags.data : [];
  if (data.length === 0) return null;

  const sorted = [...data].sort(
    (a, b) =>
      INTENSITY_RANK[a.intensity] - INTENSITY_RANK[b.intensity] || a.key.localeCompare(b.key),
  );
  const top = sorted.slice(0, 5);
  const rest = sorted.slice(5);
  const language = i18n.language ?? 'es';

  return (
    <section className={styles.section} aria-labelledby={headingId} data-testid="card-tags">
      <h2 className={styles.title} id={headingId}>
        {t('cardTagsPublic.title')}
      </h2>
      <ul className={styles.list} id={listId} aria-label={t('cardTagsPublic.listLabel')}>
        {top.map((tag) => (
          <TagItem key={tag.tag_id} tag={tag} language={language} />
        ))}
        {expanded
          ? rest.map((tag) => <TagItem key={tag.tag_id} tag={tag} language={language} />)
          : null}
      </ul>
      {rest.length > 0 ? (
        <button
          className={`button ghost ${styles.toggle}`}
          type="button"
          aria-expanded={expanded}
          aria-controls={listId}
          onClick={() => setExpanded((current) => !current)}
        >
          {expanded ? t('cardTagsPublic.showLess') : t('cardTagsPublic.viewAll')}
          <span aria-hidden="true">{expanded ? '▴' : '▾'}</span>
        </button>
      ) : null}
    </section>
  );
}
