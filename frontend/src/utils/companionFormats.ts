/**
 * Formats where Companion can actually be used (Wizards/Scryfall, December 2026).
 * Standard and Pauper currently have no legal Companion cards; Limited depends on
 * the drafted product, and Casual imposes no legality restrictions.
 */
const COMPANION_FORMAT_NAMES = new Set([
  'commander',
  'modern',
  'legacy',
  'vintage',
  'pioneer',
  'historic',
  'timeless',
  'brawl',
  'casual',
]);

export function formatAllowsCompanion(formatName?: string | null): boolean {
  if (formatName == null) return false;
  return COMPANION_FORMAT_NAMES.has(formatName.trim().toLowerCase());
}
