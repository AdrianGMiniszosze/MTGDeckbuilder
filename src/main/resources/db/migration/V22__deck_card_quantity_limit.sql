-- Keep the per-row quantity cap aligned with the API contract.
ALTER TABLE card_deck
    ADD CONSTRAINT card_deck_quantity_max_check
    CHECK (quantity <= 9999);

COMMENT ON COLUMN card_deck.quantity IS
    'Copies in this row (1..9999).';
