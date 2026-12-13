import { describe, expect, it } from 'vitest';
import { buildDeckExport } from './deckExport';
import type { CompleteDeck, DeckCard } from '../api/decks';

function card(overrides: Partial<DeckCard> & { card_id: number; quantity: number }): DeckCard {
  return {
    card_name: 'Card',
    set_code: 'TST',
    collector_number: '1',
    finish: 'nonfoil',
    section: 'main',
    ...overrides,
  } as DeckCard;
}

function deck(overrides: Partial<CompleteDeck> = {}): CompleteDeck {
  return {
    id: 1,
    user_id: 1,
    deck_name: 'Test Deck',
    format: 1,
    main_board: [],
    side_board: [],
    maybe_board: [],
    commander_card_ids: [],
    ...overrides,
  } as CompleteDeck;
}

describe('buildDeckExport', () => {
  it('exports commanders, deck, sideboard and maybe in Moxfield format', () => {
    const text = buildDeckExport(
      deck({
        commander_card_ids: [1],
        main_board: [
          card({ card_id: 1, quantity: 1, card_name: 'Krenko, Mob Boss', set_code: 'dmu', collector_number: '123' }),
          card({ card_id: 2, quantity: 4, card_name: 'Lightning Bolt', set_code: '2x2', collector_number: '117', finish: 'foil' }),
        ],
        side_board: [card({ card_id: 3, quantity: 2, card_name: 'Red Elemental Blast', section: 'sideboard' })],
        maybe_board: [card({ card_id: 4, quantity: 1, card_name: 'Mana Crypt', section: 'maybeboard' })],
      }),
      'moxfield',
    );

    expect(text).toBe(
      [
        'Commander',
        '1 Krenko, Mob Boss (DMU) 123',
        '',
        'Deck',
        '4 Lightning Bolt (2X2) 117 *F*',
        '',
        'Sideboard',
        '2 Red Elemental Blast (TST) 1',
        '',
        'Maybeboard',
        '1 Mana Crypt (TST) 1',
        '',
      ].join('\n'),
    );
  });

  it('omits finish markers for Arena and skips empty sections', () => {
    const text = buildDeckExport(
      deck({
        main_board: [
          card({ card_id: 1, quantity: 1, card_name: 'Mox Diamond', finish: 'etched' }),
        ],
      }),
      'arena',
    );

    expect(text).toBe('Deck\n1 Mox Diamond (TST) 1\n');
  });

  it('returns a single newline for an empty deck', () => {
    expect(buildDeckExport(deck(), 'arena')).toBe('\n');
  });

  it('omits the printing when set or collector is missing', () => {
    const text = buildDeckExport(
      deck({
        main_board: [
          card({ card_id: 1, quantity: 2, card_name: 'Unknown', set_code: null, collector_number: null }),
        ],
      }),
      'moxfield',
    );
    expect(text).toContain('2 Unknown\n');
  });
});
