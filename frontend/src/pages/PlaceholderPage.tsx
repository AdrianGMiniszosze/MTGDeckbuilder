import { useTranslation } from 'react-i18next';
import { StatusBadge } from '../components/StatusBadge';

interface PlaceholderPageProps {
  titleKey: string;
  descriptionKey: string;
  phase: string;
}

export function PlaceholderPage({ titleKey, descriptionKey, phase }: PlaceholderPageProps) {
  const { t } = useTranslation();

  return (
    <section className="page">
      <p className="eyebrow">{t('placeholder.eyebrow')}</p>
      <h1>{t(titleKey)}</h1>
      <p className="lede">{t(descriptionKey)}</p>
      <p className="placeholder-note">
        <StatusBadge tone="warning">{t('placeholder.pending')}</StatusBadge>{' '}
        {t('placeholder.note', { phase })}
      </p>
    </section>
  );
}
