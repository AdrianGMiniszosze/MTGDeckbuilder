import type { Card } from '../api/cards';

/**
 * The API leaves the card-level mana cost empty for transform and modal DFC
 * cards; the front face carries the cost that belongs in lists and previews.
 */
export function displayManaCost(card: Card): string | null {
  const ownCost = card.mana_cost?.trim();
  if (ownCost) return card.mana_cost ?? null;

  const faces = card.card_faces ?? [];
  const front = faces.find((face) => face.face_index === 0) ?? faces[0];
  const faceCost = front?.mana_cost?.trim();
  return faceCost ? front.mana_cost : null;
}
