import { useMemo, type ChangeEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { SelectField } from './SelectField';

// ISO 3166-1 alpha-2 codes. Names come from Intl.DisplayNames, so the list
// follows the active UI language without duplicating 249 translations.
const COUNTRY_CODES = `
AD AE AF AG AI AL AM AO AQ AR AS AT AU AW AX AZ BA BB BD BE BF BG BH BI BJ
BL BM BN BO BQ BR BS BT BV BW BY BZ CA CC CD CF CG CH CI CK CL CM CN CO CR
CU CV CW CX CY CZ DE DJ DK DM DO DZ EC EE EG EH ER ES ET FI FJ FK FM FO FR
GA GB GD GE GF GG GH GI GL GM GN GP GQ GR GS GT GU GW GY HK HM HN HR HT HU
ID IE IL IM IN IO IQ IR IS IT JE JM JO JP KE KG KH KI KM KN KP KR KW KY KZ
LA LB LC LI LK LR LS LT LU LV LY MA MC MD ME MF MG MH MK ML MM MN MO MP MQ
MR MS MT MU MV MW MX MY MZ NA NC NE NF NG NI NL NO NP NR NU NZ OM PA PE PF
PG PH PK PL PM PN PR PS PT PW PY QA RE RO RS RU RW SA SB SC SD SE SG SH SI
SJ SK SL SM SN SO SR SS ST SV SX SY SZ TC TD TF TG TH TJ TK TL TM TN TO TR
TT TV TW TZ UA UG UM US UY UZ VA VC VE VG VI VN VU WF WS YE YT ZA ZM ZW
`
  .trim()
  .split(/\s+/);

interface CountryOption {
  code: string;
  name: string;
}

function countryNames(locale: string): Intl.DisplayNames | null {
  try {
    return typeof Intl.DisplayNames === 'function'
      ? new Intl.DisplayNames([locale], { type: 'region' })
      : null;
  } catch {
    return null;
  }
}

export function CountrySelect({
  label,
  name,
  value,
  error,
  required,
  autoComplete = 'country-name',
  onChange,
}: {
  label: string;
  name: string;
  value: string;
  error?: string;
  required?: boolean;
  autoComplete?: string;
  onChange: (event: ChangeEvent<HTMLSelectElement>) => void;
}) {
  const { t, i18n } = useTranslation();
  const locale = i18n.language;

  const options = useMemo<CountryOption[]>(() => {
    const names = countryNames(locale);
    return COUNTRY_CODES.map((code) => {
      let name = code;
      try {
        name = names?.of(code) ?? code;
      } catch {
        name = code;
      }
      return { code, name };
    }).sort((first, second) => first.name.localeCompare(second.name, locale));
  }, [locale]);

  const known = options.some((option) => option.code === value);
  const showRawValue = value !== '' && !known;

  return (
    <SelectField
      label={label}
      name={name}
      required={required}
      autoComplete={autoComplete}
      value={value}
      error={error}
      onChange={onChange}
    >
      <option value="">{t('auth.fields.countryPlaceholder')}</option>
      {showRawValue ? <option value={value}>{value}</option> : null}
      {options.map((option) => (
        <option key={option.code} value={option.code}>
          {option.name}
        </option>
      ))}
    </SelectField>
  );
}
