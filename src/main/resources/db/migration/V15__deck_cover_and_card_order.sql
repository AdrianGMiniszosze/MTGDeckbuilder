-- Art crop URL and derived deck cover, plus card insertion order.
ALTER TABLE cards ADD COLUMN art_crop_url TEXT;

-- Existing rows were imported from Scryfall normal images; derive the art crop
-- for them once. New rows are filled by the importer from image_uris.art_crop.
UPDATE cards
SET art_crop_url = replace(image_url, '/normal/', '/art_crop/')
WHERE image_url LIKE '%/normal/%';

ALTER TABLE decks ADD COLUMN cover_card_id BIGINT REFERENCES cards(id) ON DELETE SET NULL;

ALTER TABLE card_deck ADD COLUMN added_at TIMESTAMPTZ NOT NULL DEFAULT now();

-- Backfill the cover for existing decks: latest non-land main card, else the
-- first main card. New mutations keep this in sync from Java.
UPDATE decks d
SET cover_card_id = COALESCE(
    (
        SELECT cd.card_id
        FROM card_deck cd
        JOIN cards c ON c.id = cd.card_id
        WHERE cd.deck_id = d.id
          AND cd.section = 'main'
          AND LOWER(c.type_line) NOT LIKE '%land%'
        ORDER BY cd.added_at DESC, cd.id DESC
        LIMIT 1
    ),
    (
        SELECT cd.card_id
        FROM card_deck cd
        WHERE cd.deck_id = d.id
          AND cd.section = 'main'
        ORDER BY cd.added_at ASC, cd.id ASC
        LIMIT 1
    )
);

CREATE INDEX idx_decks_cover ON decks(cover_card_id);
CREATE INDEX idx_card_deck_deck_added ON card_deck(deck_id, added_at);
