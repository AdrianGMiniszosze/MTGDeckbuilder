import { useTranslation } from 'react-i18next';
import { isApiError } from '../api/errors';

/** Maps an API error code to a translated message; unknown failures stay generic. */
export function useErrorMessage() {
  const { t } = useTranslation();

  return (error: unknown): string => {
    if (isApiError(error)) {
      return t(`errors.${error.code}`, { defaultValue: t('errors.UNKNOWN') });
    }
    return t('errors.UNKNOWN');
  };
}
