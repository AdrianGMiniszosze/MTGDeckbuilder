-- ----------------------------------------------------------------------------
-- V24 - Optimistic concurrency version for decks (D-091)
-- ----------------------------------------------------------------------------
-- Existing decks start at version 1. Every successful mutating write bumps it
-- once; stale If-Match values are rejected with 409 STALE_DECK_VERSION.
-- ----------------------------------------------------------------------------
ALTER TABLE decks
    ADD COLUMN version BIGINT NOT NULL DEFAULT 1;

ALTER TABLE decks
    ADD CONSTRAINT decks_version_positive_check CHECK (version > 0);
