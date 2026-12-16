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
  it('exports a Commander deck with Commander and Deck sections in detail', () => {
    const text = buildDeckExport(
      deck({
        commander_card_ids: [1],
        main_board: [
          card({ card_id: 1, quantity: 1, card_name: 'Krenko, Mob Boss', set_code: 'dmu', collector_number: '123' }),
          card({ card_id: 2, quantity: 4, card_name: 'Lightning Bolt', set_code: '2x2', collector_number: '117', finish: 'foil' }),
        ],
        side_board: [card({ card_id: 3, quantity: 2, card_name: 'Legacy Sideboard', section: 'sideboard' })],
      }),
      'detailed',
      true,
    );

    expect(text).toBe(
      [
        'Commander',
        '1 Krenko, Mob Boss (DMU) 123',
        '',
        'Deck',
        '4 Lightning Bolt (2X2) 117 *F*',
        '',
      ].join('\n'),
    );
    expect(text).not.toContain('Sideboard');
  });

  it('exports a 1v1 deck with Maindeck and Sideboard sections', () => {
    const text = buildDeckExport(
      deck({
        main_board: [card({ card_id: 1, quantity: 4, card_name: 'Lightning Bolt' })],
        side_board: [
          card({ card_id: 2, quantity: 2, card_name: 'Red Elemental Blast', section: 'sideboard' }),
        ],
      }),
      'detailed',
      false,
    );

    expect(text).toBe(
      [
        'Maindeck',
        '4 Lightning Bolt (TST) 1',
        '',
        'Sideboard',
        '2 Red Elemental Blast (TST) 1',
        '',
      ].join('\n'),
    );
  });

  it('exports only quantity and name in simple mode', () => {
    const text = buildDeckExport(
      deck({
        main_board: [
          card({ card_id: 1, quantity: 4, card_name: 'Lightning Bolt', finish: 'etched' }),
        ],
        side_board: [card({ card_id: 2, quantity: 2, card_name: 'Pyroblast', section: 'sideboard' })],
      }),
      'simple',
      false,
    );

    expect(text).toBe('Maindeck\n4 Lightning Bolt\n\nSideboard\n2 Pyroblast\n');
  });

  it('exports the companion section in a Commander list', () => {
    const text = buildDeckExport(
      deck({
        commander_card_ids: [1],
        main_board: [
          card({
            card_id: 1,
            quantity: 1,
            card_name: 'Krenko, Mob Boss',
            set_code: 'dmu',
            collector_number: '123',
          }),
        ],
      }),
      'detailed',
      true,
      {
        card_name: 'Lurrus of the Dream-Den',
        set_code: 'iko',
        collector_number: '226',
      },
    );

    expect(text).toBe(
      [
        'Commander',
        '1 Krenko, Mob Boss (DMU) 123',
        '',
        'Companion',
        '1 Lurrus of the Dream-Den (IKO) 226',
        '',
      ].join('\n'),
    );
  });

  it('omits the printing when set or collector is missing', () => {
    const text = buildDeckExport(
      deck({
        main_board: [
          card({ card_id: 1, quantity: 2, card_name: 'Unknown', set_code: null, collector_number: null }),
        ],
      }),
      'detailed',
      false,
    );
    expect(text).toContain('2 Unknown\n');
  });

  it('returns a single newline for an empty deck', () => {
    expect(buildDeckExport(deck(), 'simple', false)).toBe('\n');
  });
});
