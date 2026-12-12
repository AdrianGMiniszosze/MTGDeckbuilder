-- Per-row deck card finish. Existing rows become nonfoil.
ALTER TABLE card_deck
    ADD COLUMN finish TEXT NOT NULL DEFAULT 'nonfoil';

ALTER TABLE card_deck
    ADD CONSTRAINT card_deck_finish_check
    CHECK (finish IN ('nonfoil', 'foil', 'etched'));

-- The row identity now includes the finish. The old constraint was created
-- inline in V1, so its PostgreSQL-generated name is used explicitly.
ALTER TABLE card_deck
    DROP CONSTRAINT card_deck_deck_id_card_id_section_key;

ALTER TABLE card_deck
    ADD CONSTRAINT card_deck_deck_id_card_id_section_finish_key
    UNIQUE (deck_id, card_id, section, finish);

COMMENT ON TABLE card_deck IS
    'Deck composition: card, quantity, section (main/sideboard/maybeboard) and finish (nonfoil/foil/etched). Row identity includes finish.';
