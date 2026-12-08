import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import type { ReactNode } from 'react';
import { symbolFile } from '../mana/symbols';
import styles from './ManaCost.module.css';

const TOKEN_PATTERN = /\{([^{}]+)\}/g;
const COLOR_TOKENS = new Set(['W', 'U', 'B', 'R', 'G', 'C']);
const NAMED_TOKENS = new Set([
  'T',
  'Q',
  'X',
  'S',
  'E',
  'P',
  'A',
  'TK',
  'PW',
  'CHAOS',
]);

interface Piece {
  key: string;
  token: string;
  file: string | null;
}

function parseMana(value: string): Piece[] {
  const pieces: Piece[] = [];
  let index = 0;
  for (const match of value.matchAll(TOKEN_PATTERN)) {
    const token = match[1].trim();
    if (!token) continue;
    pieces.push({
      key: `${index++}-${token}`,
      token,
      file: symbolFile(token),
    });
  }
  if (pieces.length === 0 && value.trim()) {
    pieces.push({ key: 'raw', token: value.trim(), file: null });
  }
  return pieces;
}

function colorName(token: string, t: TFunction): string {
  return COLOR_TOKENS.has(token) ? t(`mana.${token}`) : token;
}

/**
 * Accessible description for one symbol. Hybrid and phyrexian costs are read
 * as their alternatives, never as colour alone, and unknown tokens keep their
 * literal text so nothing is lost.
 */
function labelFor(token: string, t: TFunction): string {
  const key = token.trim().toUpperCase();
  if (/^\d+$/.test(key)) return t('mana.generic', { count: Number(key) });
  if (key === '½') return t('mana.half');
  if (key === '∞') return t('mana.infinity');
  if (COLOR_TOKENS.has(key)) return t(`mana.${key}`);
  if (NAMED_TOKENS.has(key)) return t(`mana.${key}`);

  const parts = key.split('/');
  if (parts.length === 2) {
    const [first, second] = parts;
    if (second === 'P') return t('mana.phyrexian', { color: colorName(first, t) });
    if (/^\d+$/.test(first)) return t('mana.hybridGeneric', { color: colorName(second, t) });
    return t('mana.hybrid', { a: colorName(first, t), b: colorName(second, t) });
  }
  if (parts.length === 3 && parts[2] === 'P') {
    return t('mana.hybridPhyrexian', {
      a: colorName(parts[0], t),
      b: colorName(parts[1], t),
    });
  }

  return t('mana.unknown', { symbol: token });
}

interface ManaCostProps {
  value: string | null | undefined;
  className?: string;
  ariaLabel?: string;
}

/**
 * Renders a Scryfall-style mana cost such as `{2}{W}{U}` with the local symbol
 * set. Every symbol carries an accessible name; a token without an SVG falls
 * back to a text pip so nothing is lost.
 */
export function ManaCost({ value, className, ariaLabel }: ManaCostProps) {
  const { t } = useTranslation();
  if (!value) return null;

  const pieces = parseMana(value);
  if (pieces.length === 0) return null;

  const label =
    ariaLabel ??
    t('mana.costLabel', {
      cost: pieces.map((piece) => labelFor(piece.token, t)).join(', '),
    });

  return (
    <span className={[styles.cost, className].filter(Boolean).join(' ')} role="img" aria-label={label}>
      {pieces.map((piece) =>
        piece.file ? (
          <img
            key={piece.key}
            className={styles.symbol}
            src={`${import.meta.env.BASE_URL}symbols/${piece.file}`}
            alt=""
            aria-hidden="true"
            loading="lazy"
          />
        ) : (
          <span key={piece.key} className="mana-pip" aria-hidden="true">
            {piece.token}
          </span>
        ),
      )}
    </span>
  );
}

/**
 * Rules text with inline mana symbols. Unlike ManaCost, each symbol is a
 * separate inline image and the surrounding prose is preserved verbatim.
 */
export function ManaText({
  value,
  className,
}: {
  value: string | null | undefined;
  className?: string;
}) {
  const { t } = useTranslation();
  if (!value) return null;

  const nodes: ReactNode[] = [];
  let lastIndex = 0;

  for (const match of value.matchAll(TOKEN_PATTERN)) {
    const raw = match[0];
    const token = match[1].trim();
    const index = match.index ?? 0;
    if (index > lastIndex) nodes.push(value.slice(lastIndex, index));

    const file = token ? symbolFile(token) : null;
    if (file) {
      const label = labelFor(token, t);
      nodes.push(
        <img
          key={`${index}-${token}`}
          className={styles.inlineSymbol}
          src={`${import.meta.env.BASE_URL}symbols/${file}`}
          alt={label}
          title={label}
          loading="lazy"
        />,
      );
    } else if (token) {
      nodes.push(raw);
    }

    lastIndex = index + raw.length;
  }

  if (lastIndex < value.length) nodes.push(value.slice(lastIndex));

  return <span className={className}>{nodes}</span>;
}
