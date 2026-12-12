import { describe, expect, it } from 'vitest';
import type { DeckCard } from '../api/decks';
import {
  categoryForCard,
  deckStats,
  groupCards,
} from './deckView';

function card(overrides: Partial<DeckCard>): DeckCard {
  return {
    card_id: 1,
    quantity: 1,
    section: 'main',
    finish: 'nonfoil',
    card_name: 'Card',
    type_line: 'Instant',
    mana_cost: '{1}{U}',
    cmc: 2,
    ...overrides,
  };
}

describe('categoryForCard', () => {
  it('uses the front face and keeps creatures and lands first', () => {
    expect(categoryForCard(card({ type_line: 'Legendary Creature — Human' }))).toBe('creatures');
    expect(categoryForCard(card({ type_line: 'Artifact Creature — Golem' }))).toBe('creatures');
    expect(categoryForCard(card({ type_line: 'Artifact Land' }))).toBe('lands');
    expect(categoryForCard(card({ type_line: 'Land Creature — Forest Dryad' }))).toBe('lands');
    expect(categoryForCard(card({ type_line: 'Instant // Land' }))).toBe('instants');
    expect(categoryForCard(card({ type_line: 'Legendary Planeswalker — Teferi' }))).toBe(
      'planeswalkers',
    );
    expect(categoryForCard(card({ type_line: 'Battle — Siege' }))).toBe('battles');
    expect(categoryForCard(card({ type_line: 'Artifact — Equipment' }))).toBe('artifacts');
    expect(categoryForCard(card({ type_line: 'Enchantment — Aura' }))).toBe('enchantments');
    expect(categoryForCard(card({ type_line: 'Kindred — Elf' }))).toBe('other');
    expect(categoryForCard(card({ type_line: undefined }))).toBe('other');
  });
});

describe('groupCards', () => {
  it('returns non-empty groups in presentation order with alphabetical cards', () => {
    const groups = groupCards([
      card({ card_id: 1, card_name: 'Island', type_line: 'Basic Land — Island' }),
      card({ card_id: 2, card_name: 'Zap', type_line: 'Instant' }),
      card({ card_id: 3, card_name: 'Counterspell', type_line: 'Instant' }),
      card({ card_id: 4, card_name: 'Bear', type_line: 'Creature — Bear' }),
    ]);

    expect(groups.map((group) => group.category)).toEqual(['creatures', 'instants', 'lands']);
    expect(groups[1].cards.map((item) => item.card_name)).toEqual(['Counterspell', 'Zap']);
  });
});

describe('deckStats', () => {
  it('counts every card type, colors and non-land mana value', () => {
    const stats = deckStats([
      card({ card_id: 1, quantity: 4, type_line: 'Creature — Goblin', mana_cost: '{R}', cmc: 1 }),
      card({ card_id: 2, quantity: 4, type_line: 'Instant', mana_cost: '{1}{R}', cmc: 2 }),
      card({ card_id: 3, quantity: 2, type_line: 'Artifact', mana_cost: '{2}', cmc: 3 }),
      card({ card_id: 4, quantity: 20, type_line: 'Basic Land — Mountain', mana_cost: null, cmc: 0 }),
    ]);

    expect(stats.total).toBe(30);
    expect(stats.categories.creatures).toBe(4);
    expect(stats.categories.instants).toBe(4);
    expect(stats.categories.artifacts).toBe(2);
    expect(stats.categories.lands).toBe(20);
    expect(stats.curve).toEqual([0, 4, 4, 2, 0, 0, 0, 0]);
    expect(stats.averageMana).toBeCloseTo((4 * 1 + 4 * 2 + 2 * 3) / 10);
    expect(stats.colors).toEqual({ W: 0, U: 0, B: 0, R: 8, G: 0 });
  });

  it('avoids dividing by zero on a land-only deck', () => {
    const stats = deckStats([
      card({ card_id: 1, quantity: 20, type_line: 'Basic Land — Island', mana_cost: null, cmc: 0 }),
    ]);

    expect(stats.averageMana).toBe(0);
    expect(stats.categories.creatures).toBe(0);
    expect(stats.categories.lands).toBe(20);
  });
});
