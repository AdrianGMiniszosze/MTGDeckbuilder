-- Top-level loyalty for single-faced planeswalkers. Multi-face printings keep
-- loyalty and defense on card_faces; top-level defense is intentionally not
-- stored because only two Unknown Event printings use it.
ALTER TABLE cards
    ADD COLUMN loyalty TEXT;

COMMENT ON COLUMN cards.loyalty IS
    'Scryfall top-level loyalty; null when absent.';
