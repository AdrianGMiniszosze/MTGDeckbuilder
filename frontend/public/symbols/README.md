# Mana symbols

The 84 SVGs in this folder are the official Magic: The Gathering mana and
counter symbols, distributed by [Scryfall](https://scryfall.com/docs/api/card-symbols)
for fan content. They are the same files the project mockups use.

- Source: `https://svgs.scryfall.io/card-symbols/<FILE>.svg`, listed by
  `https://api.scryfall.com/symbology`.
- `src/mana/symbols.ts` maps a cost token (`W/U`, `2/W`, `W/U/P`, `½`, `∞`, …)
  to its file. Do not hand-edit it; regenerate from the symbology endpoint.
- File names drop the braces and slashes: `{W/U}` → `WU.svg`, `{2/W}` → `2W.svg`.
  Two tokens use a word: `{½}` → `HALF.svg`, `{∞}` → `INFINITY.svg`.
- Symbols are trademarks of Wizards of the Coast. Keep the fan-content policy in
  mind if this project is ever published commercially.
