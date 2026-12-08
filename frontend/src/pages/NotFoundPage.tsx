import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';

export function NotFoundPage() {
  const { t } = useTranslation();

  return (
    <section className="page">
      <p className="eyebrow">{t('notFound.eyebrow')}</p>
      <h1>{t('notFound.title')}</h1>
      <p className="lede">{t('notFound.description')}</p>
      <p className="placeholder-note">
        <Link className="button" to="/">
          {t('common.backHome')}
        </Link>
      </p>
    </section>
  );
}
