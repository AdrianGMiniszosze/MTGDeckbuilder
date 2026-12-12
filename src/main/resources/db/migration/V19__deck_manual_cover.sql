-- Manual cover selection. The derived cover keeps applying until the owner
-- picks a card; `cover_manual` lets card edits preserve that choice.
ALTER TABLE decks
    ADD COLUMN cover_manual BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN decks.cover_manual IS
    'True when the owner chose cover_card_id; false keeps the derived cover.';
