-- Case-insensitive substring search over card names.
--
-- The B-tree on cards(card_name) cannot serve a leading-wildcard LIKE
-- ('%term%'). A trigram GIN index on lower(card_name) can.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_cards_name_trgm
    ON cards USING gin (lower(card_name) gin_trgm_ops);
