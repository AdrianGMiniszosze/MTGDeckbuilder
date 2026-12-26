-- Read-only preflight/postflight checks for applying migrations V16-V31 to an
-- existing database. Run against a restored production backup (or a read-only
-- production snapshot) before deploying, and again after Flyway finishes.
-- Every statement is a SELECT; nothing here mutates data or schema.

-- 1. Migration state (skip on an empty database with no Flyway history).
SELECT installed_rank, version, description, success, installed_on
FROM flyway_schema_history
ORDER BY installed_rank DESC
LIMIT 10;

-- 2. Extension availability and current installation state.
-- V1 needs vector; V16 needs pg_trgm. A missing installed_version before V16
-- means the migration role must be able to create it or the DBA must install it.
SELECT name, installed_version, default_version
FROM pg_available_extensions
WHERE name IN ('vector', 'pg_trgm')
ORDER BY name;

-- 3. Migration role capabilities. Superuser or a trusted extension (pg_trgm is
-- trusted on supported PostgreSQL versions) can usually create the extension;
-- managed providers may still require an allowlist or DBA pre-install.
SELECT current_user AS migration_role,
       r.rolsuper AS is_superuser,
       r.rolcreaterole AS can_create_roles,
       r.rolcreatedb AS can_create_databases,
       has_database_privilege(current_database(), 'CREATE') AS can_create_in_database
FROM pg_roles r
WHERE r.rolname = current_user;

-- 4. V16 and V31 GIN index state. Every present index must be valid; an invalid
-- index left by a failed concurrent build must be dropped and rebuilt before
-- the migration sees it as present. If absent on populated tables, prebuild them with
-- CREATE INDEX CONCURRENTLY idx_cards_name_trgm ON cards USING gin (lower(card_name) gin_trgm_ops);
-- CREATE INDEX CONCURRENTLY idx_cards_text_trgm ON cards USING gin (lower(card_text) gin_trgm_ops);
-- CREATE INDEX CONCURRENTLY idx_decks_name_trgm ON decks USING gin (lower(deck_name) gin_trgm_ops);
-- outside a transaction before running Flyway, or plan a maintenance window.
SELECT c.relname AS index_name,
       i.indisvalid,
       i.indisready,
       pg_get_indexdef(c.oid) AS definition
FROM pg_class c
JOIN pg_index i ON i.indexrelid = c.oid
WHERE c.relname IN ('idx_cards_name_trgm', 'idx_cards_text_trgm', 'idx_decks_name_trgm')
ORDER BY c.relname;

-- 5. V22 preflight: any row above the per-row cap makes the CHECK migration
-- fail. Expected over_limit = 0 and null_quantity = 0. Resolve rows manually
-- with a business decision; do not truncate silently.
SELECT COUNT(*) FILTER (WHERE quantity > 9999) AS over_limit,
       COUNT(*) FILTER (WHERE quantity IS NULL) AS null_quantity
FROM card_deck;

SELECT deck_id, card_id, section, finish, quantity
FROM card_deck
WHERE quantity > 9999 OR quantity IS NULL
ORDER BY deck_id, card_id, section, finish;

-- 6. V21 informational preflight: published private rows are normalized by the
-- migration and then blocked by decks_published_public_check.
SELECT COUNT(*) AS published_private
FROM decks
WHERE status = 'published' AND is_private;

-- 7. V23 preflight: counts of legacy values that will be lowercased and
-- trimmed. Blank values are not normalized away and should be reviewed.
SELECT COUNT(*) FILTER (WHERE pending_email <> lower(btrim(pending_email))) AS unnormalized_pending_email,
       COUNT(*) FILTER (WHERE btrim(pending_email) = '') AS blank_pending_email
FROM users
WHERE pending_email IS NOT NULL;

SELECT id, email, pending_email
FROM users
WHERE pending_email IS NOT NULL
  AND (pending_email <> lower(btrim(pending_email)) OR btrim(pending_email) = '')
ORDER BY id;

SELECT COUNT(*) FILTER (WHERE context <> lower(btrim(context))) AS unnormalized_email_change_context,
       COUNT(*) FILTER (WHERE btrim(context) = '') AS blank_email_change_context
FROM account_action_tokens
WHERE purpose = 'EMAIL_CHANGE' AND context IS NOT NULL;

SELECT id, user_id, context
FROM account_action_tokens
WHERE purpose = 'EMAIL_CHANGE'
  AND context IS NOT NULL
  AND (context <> lower(btrim(context)) OR btrim(context) = '')
ORDER BY id;

-- 8. Postflight after Flyway completes:
-- - flyway_schema_history ends with V31 and success = true;
-- - all three trigram indexes exist and indisvalid = true;
-- - both constraints below exist;
-- - the V22 query from step 5 returns over_limit = 0;
-- - the V23 queries from step 7 return unnormalized counts = 0.
SELECT conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE conname IN ('decks_published_public_check', 'card_deck_quantity_max_check')
ORDER BY conname;

-- 9. V26/V27 canonical-tag and Tagger-evidence tables exist after migration.
SELECT to_regclass('canonical_card_tags') AS canonical_card_tags,
       to_regclass('canonical_card_tag_keys') AS canonical_card_tag_keys,
       to_regclass('canonical_card_tag_assignments') AS canonical_card_tag_assignments,
       to_regclass('canonical_card_tag_proposals') AS canonical_card_tag_proposals,
       to_regclass('canonical_card_tag_audit') AS canonical_card_tag_audit,
       to_regclass('tagger_import_runs') AS tagger_import_runs,
       to_regclass('tagger_import_tags') AS tagger_import_tags,
       to_regclass('tagger_import_evidence') AS tagger_import_evidence,
       to_regclass('tagger_canonical_tag_mappings') AS tagger_canonical_tag_mappings;
