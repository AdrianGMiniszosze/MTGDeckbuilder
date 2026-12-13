import type { CompleteDeck, DeckCard, DeckFinish } from '../api/decks';

export type DeckExportStyle = 'detailed' | 'simple';

const FINISH_MARK: Partial<Record<DeckFinish, string>> = {
  foil: '*F*',
  etched: '*E*',
};

function lineFor(card: DeckCard, style: DeckExportStyle): string {
  const name = card.card_name ?? `#${card.card_id}`;
  if (style === 'simple') {
    return `${card.quantity} ${name}`;
  }

  const set = card.set_code?.toUpperCase();
  const collector = card.collector_number;
  const printing = set && collector ? ` (${set}) ${collector}` : '';
  const finish =
    card.finish && card.finish !== 'nonfoil' ? ` ${FINISH_MARK[card.finish] ?? ''}`.trimEnd() : '';
  return `${card.quantity} ${name}${printing}${finish}`;
}

/**
 * Commander lists keep the commander apart from the deck; 1v1 lists use
 * Maindeck and Sideboard. Maybeboard rows are not part of an exported list.
 */
export function buildDeckExport(
  deck: CompleteDeck,
  style: DeckExportStyle,
  commander: boolean,
): string {
  const commanderIds = new Set(deck.commander_card_ids ?? []);
  const main = deck.main_board ?? [];
  const sections: Array<[string, DeckCard[]]> = commander
    ? [
        ['Commander', main.filter((card) => commanderIds.has(card.card_id))],
        ['Deck', main.filter((card) => !commanderIds.has(card.card_id))],
      ]
    : [
        ['Maindeck', main],
        ['Sideboard', deck.side_board ?? []],
      ];

  return sections
    .filter(([, cards]) => cards.length > 0)
    .map(([title, cards]) => [title, ...cards.map((card) => lineFor(card, style))].join('\n'))
    .join('\n\n')
    .concat('\n');
}
