import type { CompleteDeck, DeckCard, DeckFinish } from '../api/decks';

export type DeckExportFormat = 'moxfield' | 'arena';

const FINISH_MARK: Partial<Record<DeckFinish, string>> = {
  foil: '*F*',
  etched: '*E*',
};

function lineFor(card: DeckCard, format: DeckExportFormat): string {
  const set = card.set_code?.toUpperCase();
  const collector = card.collector_number;
  const printing = set && collector ? ` (${set}) ${collector}` : '';
  const finish =
    format === 'moxfield' && card.finish && card.finish !== 'nonfoil'
      ? ` ${FINISH_MARK[card.finish] ?? ''}`.trimEnd()
      : '';
  return `${card.quantity} ${card.card_name ?? `#${card.card_id}`}${printing}${finish}`;
}

/**
 * Builds the text accepted by Moxfield and Arena importers. Commanders are
 * listed apart and stay in the main board of the deck model.
 */
export function buildDeckExport(deck: CompleteDeck, format: DeckExportFormat): string {
  const commanderIds = new Set(deck.commander_card_ids ?? []);
  const main = deck.main_board ?? [];
  const sections: Array<[string, DeckCard[]]> = [
    ['Commander', main.filter((card) => commanderIds.has(card.card_id))],
    ['Deck', main.filter((card) => !commanderIds.has(card.card_id))],
    ['Sideboard', deck.side_board ?? []],
    ['Maybeboard', deck.maybe_board ?? []],
  ];

  return sections
    .filter(([, cards]) => cards.length > 0)
    .map(([title, cards]) => [title, ...cards.map((card) => lineFor(card, format))].join('\n'))
    .join('\n\n')
    .concat('\n');
}
