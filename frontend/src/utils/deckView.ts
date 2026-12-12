import type { DeckCard } from '../api/decks';

export type DeckCategory =
  | 'creatures'
  | 'planeswalkers'
  | 'instants'
  | 'sorceries'
  | 'enchantments'
  | 'artifacts'
  | 'battles'
  | 'lands'
  | 'other';

/** Presentation order for both views. */
export const DECK_CATEGORIES: DeckCategory[] = [
  'creatures',
  'planeswalkers',
  'instants',
  'sorceries',
  'enchantments',
  'artifacts',
  'battles',
  'lands',
  'other',
];

/**
 * Groups by the front face only, so modal double-faced cards follow the side
 * that is actually cast. Lands win over every other type.
 */
export function categoryForCard(card: DeckCard): DeckCategory {
  const front = (card.type_line ?? '').split('//')[0].toLowerCase();
  if (front.includes('land')) return 'lands';
  if (front.includes('creature')) return 'creatures';
  if (front.includes('planeswalker')) return 'planeswalkers';
  if (front.includes('battle')) return 'battles';
  if (front.includes('instant')) return 'instants';
  if (front.includes('sorcery')) return 'sorceries';
  if (front.includes('enchantment')) return 'enchantments';
  if (front.includes('artifact')) return 'artifacts';
  return 'other';
}

export interface CardGroup {
  category: DeckCategory;
  cards: DeckCard[];
}

/** Non-empty groups in presentation order, alphabetical inside each group. */
export function groupCards(cards: DeckCard[]): CardGroup[] {
  const groups = new Map<DeckCategory, DeckCard[]>();
  for (const card of cards) {
    const category = categoryForCard(card);
    const list = groups.get(category) ?? [];
    list.push(card);
    groups.set(category, list);
  }

  return DECK_CATEGORIES.flatMap((category) => {
    const list = groups.get(category);
    if (!list || list.length === 0) return [];
    return [
      {
        category,
        cards: [...list].sort((a, b) =>
          (a.card_name ?? '').localeCompare(b.card_name ?? ''),
        ),
      },
    ];
  });
}

export function sumQuantities(cards: DeckCard[]): number {
  return cards.reduce((total, card) => total + card.quantity, 0);
}

export interface DeckStats {
  total: number;
  categories: Record<DeckCategory, number>;
  /** Nonland cards per converted mana cost, with 7 as "7 or more". */
  curve: number[];
  averageMana: number;
  colors: Record<'W' | 'U' | 'B' | 'R' | 'G', number>;
}

/** Counts the main board; lands and mana value follow the usual deck stats. */
export function deckStats(cards: DeckCard[]): DeckStats {
  let nonLands = 0;
  let manaSum = 0;
  const categories: Record<DeckCategory, number> = {
    creatures: 0,
    planeswalkers: 0,
    instants: 0,
    sorceries: 0,
    enchantments: 0,
    artifacts: 0,
    battles: 0,
    lands: 0,
    other: 0,
  };
  const colors = { W: 0, U: 0, B: 0, R: 0, G: 0 };
  const curve = Array<number>(8).fill(0);

  for (const card of cards) {
    const quantity = card.quantity;
    const category = categoryForCard(card);
    categories[category] += quantity;
    if (category === 'lands') continue;
    nonLands += quantity;
    manaSum += (card.cmc ?? 0) * quantity;
    curve[Math.min(7, Math.max(0, Math.floor(card.cmc ?? 0)))] += quantity;

    const cost = card.mana_cost ?? '';
    for (const color of ['W', 'U', 'B', 'R', 'G'] as const) {
      if (cost.includes(color)) colors[color] += quantity;
    }
  }

  return {
    total: cards.reduce((total, card) => total + card.quantity, 0),
    categories,
    curve,
    averageMana: nonLands > 0 ? manaSum / nonLands : 0,
    colors,
  };
}
