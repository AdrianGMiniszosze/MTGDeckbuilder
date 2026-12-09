import { describe, expect, it } from 'vitest';
import type { Card, CardFace } from '../api/cards';
import { displayManaCost } from './cards';

function card(overrides: Partial<Card>): Card {
  return {
    card_name: 'Test',
    cmc: 0,
    type_line: 'Instant',
    card_type: 'Instant',
    rarity: 'common',
    ...overrides,
  } as unknown as Card;
}

function face(index: number, manaCost: string): CardFace {
  return { face_index: index, name: `Face ${index}`, mana_cost: manaCost };
}

describe('displayManaCost', () => {
  it('uses the card-level cost when present', () => {
    expect(displayManaCost(card({ mana_cost: '{R}' }))).toBe('{R}');
  });

  it('keeps both halves of a split or adventure cost', () => {
    expect(displayManaCost(card({ mana_cost: '{1}{R} // {3}{U}{U}' }))).toBe(
      '{1}{R} // {3}{U}{U}',
    );
  });

  it('falls back to the front face for transform and modal DFC cards', () => {
    expect(displayManaCost(card({ mana_cost: '', card_faces: [face(0, '{U}')] }))).toBe('{U}');
    expect(displayManaCost(card({ mana_cost: null, card_faces: [face(0, '{2}{R}')] }))).toBe(
      '{2}{R}',
    );
  });

  it('picks face index zero even when the array is unordered', () => {
    expect(
      displayManaCost(
        card({
          mana_cost: '   ',
          card_faces: [face(1, '{5}{B}'), face(0, '{U}')],
        }),
      ),
    ).toBe('{U}');
  });

  it('returns null for lands and cards without any cost', () => {
    expect(displayManaCost(card({ mana_cost: null }))).toBeNull();
    expect(displayManaCost(card({ mana_cost: '   ', card_faces: [] }))).toBeNull();
    expect(displayManaCost(card({ mana_cost: '', card_faces: [face(0, '')] }))).toBeNull();
  });
});
