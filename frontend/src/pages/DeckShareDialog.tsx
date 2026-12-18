import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import {
  createDeckShareLink,
  listDeckShareLinks,
  revokeDeckShareLink,
  type DeckShareLinkCreated,
} from '../api/decks';
import { FormAlert } from '../components/FormAlert';
import { formatDate } from '../i18n/format';
import { useErrorMessage } from '../i18n/useErrorMessage';
import styles from './DeckShareDialog.module.css';

export function DeckShareDialog({
  deckId,
  onClose,
}: {
  deckId: number;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const messageFor = useErrorMessage();
  const queryClient = useQueryClient();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const urlInputRef = useRef<HTMLInputElement>(null);
  const [expiresInDays, setExpiresInDays] = useState('30');
  const [created, setCreated] = useState<DeckShareLinkCreated | null>(null);
  const [copied, setCopied] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const links = useQuery({
    queryKey: ['deck-share-links', deckId],
    queryFn: () => listDeckShareLinks(deckId),
  });

  const create = useMutation({
    mutationFn: () => createDeckShareLink(deckId, Number(expiresInDays)),
    onMutate: () => setError(null),
    onSuccess: (link) => {
      setCreated(link);
      setCopied(false);
      void queryClient.invalidateQueries({ queryKey: ['deck-share-links', deckId] });
    },
    onError: (cause) => setError(cause),
  });

  const revoke = useMutation({
    mutationFn: (linkId: number) => revokeDeckShareLink(deckId, linkId),
    onMutate: () => setError(null),
    onSuccess: (_result, linkId) => {
      if (created?.id === linkId) setCreated(null);
      void queryClient.invalidateQueries({ queryKey: ['deck-share-links', deckId] });
    },
    onError: (cause) => setError(cause),
  });

  useEffect(() => {
    const element = dialogRef.current;
    if (element && !element.open) element.showModal();
  }, []);

  const days = Number(expiresInDays);
  const validDays = Number.isInteger(days) && days >= 1 && days <= 365;

  const copyLink = async () => {
    if (!created) return;
    try {
      await navigator.clipboard.writeText(created.url);
      setCopied(true);
    } catch {
      urlInputRef.current?.focus();
      urlInputRef.current?.select();
    }
  };

  const formatDateTime = (value: string) =>
    formatDate(value, { dateStyle: 'medium', timeStyle: 'short' });

  return (
    <dialog
      ref={dialogRef}
      className={styles.dialog}
      aria-labelledby="deck-share-title"
      onClose={onClose}
      onCancel={onClose}
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
      <div className={styles.body}>
        <div className={styles.head}>
          <div>
            <h2 id="deck-share-title">{t('deckShare.title')}</h2>
            <p className={styles.hint}>{t('deckShare.hint')}</p>
          </div>
          <button
            className={styles.close}
            type="button"
            aria-label={t('common.close')}
            title={t('common.close')}
            onClick={onClose}
          >
            ×
          </button>
        </div>

        <form
          className={styles.createForm}
          onSubmit={(event) => {
            event.preventDefault();
            if (!validDays || create.isPending) return;
            create.mutate();
          }}
        >
          <label className="filter-field">
            <span className="filter-label">{t('deckShare.expiryLabel')}</span>
            <span className="field">
              <input
                type="number"
                min={1}
                max={365}
                step={1}
                value={expiresInDays}
                onChange={(event) => setExpiresInDays(event.target.value)}
                required
              />
            </span>
          </label>
          <button
            className="button primary"
            type="submit"
            disabled={!validDays || create.isPending}
          >
            {create.isPending ? t('deckShare.creating') : t('deckShare.create')}
          </button>
        </form>
        <p className={styles.hint}>{t('deckShare.expiryHint')}</p>

        {created ? (
          <section
            className={styles.created}
            aria-live="polite"
            aria-label={t('deckShare.createdTitle')}
          >
            <h3 className="sr-only">{t('deckShare.createdTitle')}</h3>
            <p className={styles.hint}>{t('deckShare.createdHint')}</p>
            <div className={styles.linkRow}>
              <label className="filter-field">
                <span className="sr-only">{t('deckShare.urlLabel')}</span>
                <span className="field">
                  <input
                    ref={urlInputRef}
                    value={created.url}
                    readOnly
                    onFocus={(event) => event.currentTarget.select()}
                  />
                </span>
              </label>
              <button className="button" type="button" onClick={() => void copyLink()}>
                {copied ? t('deckShare.copied') : t('deckShare.copy')}
              </button>
            </div>
            <p className={styles.meta}>
              {t('deckShare.expiresAt', {
                date: formatDateTime(created.expires_at),
              })}
            </p>
          </section>
        ) : null}

        {error ? <FormAlert tone="error">{messageFor(error)}</FormAlert> : null}

        <section className={styles.listSection} aria-label={t('deckShare.listTitle')}>
          <h3 className="sr-only">{t('deckShare.listTitle')}</h3>
          {links.isPending ? (
            <p className={styles.hint} role="status">
              {t('common.loading')}
            </p>
          ) : links.isError ? (
            <div className={styles.state}>
              <FormAlert tone="error">{messageFor(links.error)}</FormAlert>
              <button className="button" type="button" onClick={() => links.refetch()}>
                {t('common.retry')}
              </button>
            </div>
          ) : links.data.links.length === 0 ? (
            <p className={styles.hint}>{t('deckShare.empty')}</p>
          ) : (
            <ul className={styles.links}>
              {links.data.links.map((link) => {
                const state = link.revoked_at
                  ? 'revoked'
                  : link.active
                    ? 'active'
                    : 'expired';
                return (
                  <li key={link.id} className={styles.linkItem}>
                    <span className={styles[state]}>{t(`deckShare.status.${state}`)}</span>
                    <span className={styles.meta}>
                      {t('deckShare.createdAt', {
                        date: formatDateTime(link.created_at),
                      })}
                    </span>
                    <span className={styles.meta}>
                      {t('deckShare.expiresAt', {
                        date: formatDateTime(link.expires_at),
                      })}
                    </span>
                    {link.active ? (
                      <button
                        className="button ghost"
                        type="button"
                        disabled={revoke.isPending && revoke.variables === link.id}
                        onClick={() => revoke.mutate(link.id)}
                      >
                        {revoke.isPending && revoke.variables === link.id
                          ? t('deckShare.revoking')
                          : t('deckShare.revoke')}
                      </button>
                    ) : null}
                  </li>
                );
              })}
            </ul>
          )}
        </section>

        <div className={styles.actions}>
          <button className="button ghost" type="button" onClick={onClose}>
            {t('common.close')}
          </button>
        </div>
      </div>
    </dialog>
  );
}
