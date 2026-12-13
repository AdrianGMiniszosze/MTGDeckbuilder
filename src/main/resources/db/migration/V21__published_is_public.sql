-- Published means public. Old published rows may still be private from the
-- first review rollout; normalize them and forbid the contradiction.
UPDATE decks SET is_private = FALSE WHERE status = 'published';

ALTER TABLE decks ADD CONSTRAINT decks_published_public_check
    CHECK (status <> 'published' OR is_private = FALSE);

COMMENT ON COLUMN decks.is_private IS
    'Internal only: drafts are private; published decks are always public.';
