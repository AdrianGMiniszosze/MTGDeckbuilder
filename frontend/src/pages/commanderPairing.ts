/**
 * Commander pairing rules that the picker can answer from the search DTO.
 * Mirrors `CommanderRules` on the backend: the server remains the source of
 * truth, this only stops the UI from offering an illegal second commander.
 */
export interface CommanderCandidate {
  id: number;
  name: string;
  typeLine?: string | null;
  cardText?: string | null;
}

const PARTNER_WITH = /partner with ([^\n(]+)/i;

function normalize(value: string | null | undefined): string {
  return (value ?? '').toLowerCase().replace(/\u2019/g, "'");
}

function text(card: CommanderCandidate): string {
  return normalize(card.cardText);
}

function typeLine(card: CommanderCandidate): string {
  return normalize(card.typeLine);
}

function hasKeyword(card: CommanderCandidate, keyword: string): boolean {
  return text(card).includes(normalize(keyword));
}

export function isBackground(card: CommanderCandidate): boolean {
  const line = typeLine(card);
  return line.includes('background') && line.includes('enchantment');
}

export function isDoctor(card: CommanderCandidate): boolean {
  const line = typeLine(card);
  return line.includes('doctor') && line.includes('creature');
}

/** Name a "Partner with" card pairs with, or null for any other card. */
export function partnerWithName(card: CommanderCandidate): string | null {
  const match = PARTNER_WITH.exec(card.cardText ?? '');
  if (!match) return null;
  return match[1].replace(/[\s.,;:]+$/, '').trim();
}

function isGenericPartner(card: CommanderCandidate): boolean {
  return hasKeyword(card, 'partner') && partnerWithName(card) == null;
}

/** Whether this commander may take a second commander at all. */
export function canHavePartner(card: CommanderCandidate): boolean {
  return (
    partnerWithName(card) != null ||
    isBackground(card) ||
    isGenericPartner(card) ||
    hasKeyword(card, 'friends forever') ||
    hasKeyword(card, 'choose a background') ||
    hasKeyword(card, "doctor's companion")
  );
}

/** Whether the two cards form a supported partner pair. */
export function isCompatiblePartner(
  first: CommanderCandidate,
  second: CommanderCandidate,
): boolean {
  if (first.id === second.id) return false;

  const target = partnerWithName(first);
  if (target != null) {
    const back = partnerWithName(second);
    return (
      normalize(second.name) === normalize(target) &&
      back != null &&
      normalize(first.name) === normalize(back)
    );
  }
  if (partnerWithName(second) != null) return false;

  if (isBackground(first)) return hasKeyword(second, 'choose a background');
  if (isBackground(second)) return hasKeyword(first, 'choose a background');

  if (hasKeyword(first, "doctor's companion") && isDoctor(second)) return true;
  if (hasKeyword(second, "doctor's companion") && isDoctor(first)) return true;

  if (hasKeyword(first, 'friends forever') && hasKeyword(second, 'friends forever')) {
    return true;
  }

  return isGenericPartner(first) && isGenericPartner(second);
}

/** A Background is never a legal commander on its own. */
export function needsPartner(card: CommanderCandidate): boolean {
  return isBackground(card) && !hasKeyword(card, 'choose a background');
}
