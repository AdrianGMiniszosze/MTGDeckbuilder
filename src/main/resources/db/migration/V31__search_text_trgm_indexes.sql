-- Accelerate the case-insensitive substring filters used for card text and deck names.
-- V16 already installs pg_trgm.
CREATE INDEX IF NOT EXISTS idx_cards_text_trgm
    ON cards USING gin (lower(card_text) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_decks_name_trgm
    ON decks USING gin (lower(deck_name) gin_trgm_ops);
