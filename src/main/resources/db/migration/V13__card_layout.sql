-- Scryfall card layout. Needed to render split/Room and flip cards correctly:
-- their faces have no image_uris and the composite image has a layout-specific
-- orientation.
ALTER TABLE cards
    ADD COLUMN layout TEXT;

COMMENT ON COLUMN cards.layout IS
    'Scryfall top-level layout; null when absent.';
