-- Read-only preflight/postflight checks for applying migrations V16-V35 to an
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

-- 8. V33 preflight: legacy hyphenated keys are normalized to underscore slugs.
-- The migration aborts when two keys collide after replacing '-' with '_' and
-- its final CHECK constraints reject any key that is not a lowercase underscore
-- slug. Review these counts and the collision list before deploying.
-- These tables exist from V26/V29; on a snapshot older than V26, run this block
-- after those migrations are applied and before V33.
SELECT 'canonical_card_tags' AS table_name,
       COUNT(*) FILTER (WHERE position('-' in tag_key) > 0) AS hyphenated,
       COUNT(*) FILTER (
           WHERE replace(tag_key, '-', '_') !~ '^[a-z0-9]+(_[a-z0-9]+)*$'
       ) AS invalid_after_normalization
FROM canonical_card_tags
UNION ALL
SELECT 'canonical_card_tag_keys',
       COUNT(*) FILTER (WHERE position('-' in alias_key) > 0),
       COUNT(*) FILTER (
           WHERE replace(alias_key, '-', '_') !~ '^[a-z0-9]+(_[a-z0-9]+)*$'
       )
FROM canonical_card_tag_keys
UNION ALL
SELECT 'canonical_card_tag_proposals',
       COUNT(*) FILTER (WHERE position('-' in proposed_key) > 0),
       COUNT(*) FILTER (
           WHERE replace(proposed_key, '-', '_') !~ '^[a-z0-9]+(_[a-z0-9]+)*$'
       )
FROM canonical_card_tag_proposals
UNION ALL
SELECT 'tagging_vocabulary_gaps',
       COUNT(*) FILTER (WHERE suggested_key IS NOT NULL AND position('-' in suggested_key) > 0),
       COUNT(*) FILTER (
           WHERE suggested_key IS NOT NULL AND (
               length(replace(suggested_key, '-', '_')) > 100
               OR replace(suggested_key, '-', '_') !~ '^[a-z0-9]+(_[a-z0-9]+)*$'
           )
       )
FROM tagging_vocabulary_gaps;

-- Expected empty. V33 also aborts for normalized collisions across
-- canonical_card_tags.tag_key and canonical_card_tag_keys.alias_key.
SELECT replace(t.tag_key, '-', '_') AS normalized_key,
       t.tag_key,
       k.alias_key,
       k.key_type,
       k.tag_id
FROM canonical_card_tags t
JOIN canonical_card_tag_keys k
  ON replace(k.alias_key, '-', '_') = replace(t.tag_key, '-', '_')
WHERE NOT (k.key_type = 'primary' AND k.tag_id = t.id)
ORDER BY normalized_key, k.alias_key, t.tag_key;

-- Expected empty. V33 aborts for collisions in canonical_card_tags or
-- canonical_card_tag_keys; proposal/gap collisions also require manual review.
SELECT table_name,
       normalized_key,
       COUNT(*) AS row_count,
       string_agg(original_key, ', ' ORDER BY original_key) AS original_keys
FROM (
    SELECT 'canonical_card_tags' AS table_name,
           replace(tag_key, '-', '_') AS normalized_key,
           tag_key AS original_key
    FROM canonical_card_tags
    UNION ALL
    SELECT 'canonical_card_tag_keys', replace(alias_key, '-', '_'), alias_key
    FROM canonical_card_tag_keys
    UNION ALL
    SELECT 'canonical_card_tag_proposals', replace(proposed_key, '-', '_'), proposed_key
    FROM canonical_card_tag_proposals
    UNION ALL
    SELECT 'tagging_vocabulary_gaps', replace(suggested_key, '-', '_'), suggested_key
    FROM tagging_vocabulary_gaps
    WHERE suggested_key IS NOT NULL
) keyed
GROUP BY table_name, normalized_key
HAVING COUNT(*) > 1
ORDER BY table_name, normalized_key;

-- 8b. V35 preflight: show any existing row for the 15 playbook tags. V35
-- inserts idempotently but aborts if an existing seeded key has a different
-- family, label, definition, status or visibility.
SELECT tag_key, family, label, status, visibility
FROM canonical_card_tags
WHERE tag_key IN (
    'mana_ramp', 'draw_cards', 'loot_cards', 'rummage_cards', 'create_creature_tokens',
    'create_treasure_tokens', 'copy_creature', 'remove_creature', 'gain_life', 'tap_opponent_lands',
    'any_creature_dies', 'creature_you_control_dies', 'opponent_creature_dies',
    'opponent_land_taps_for_mana', 'artifact_affinity'
)
ORDER BY tag_key;

-- Expected empty. Any row is a registry conflict that aborts V35 before it
-- inserts tags or keys: an approved key already belongs to another tag, is an
-- alias instead of a primary key, or the matching tag uses a different primary key.
WITH expected(tag_key) AS (
    VALUES
        ('mana_ramp'), ('draw_cards'), ('loot_cards'), ('rummage_cards'),
        ('create_creature_tokens'), ('create_treasure_tokens'), ('copy_creature'),
        ('remove_creature'), ('gain_life'), ('tap_opponent_lands'),
        ('any_creature_dies'), ('creature_you_control_dies'), ('opponent_creature_dies'),
        ('opponent_land_taps_for_mana'), ('artifact_affinity')
)
SELECT expected.tag_key,
       CASE
           WHEN existing.id IS NULL THEN 'key_without_matching_tag'
           WHEN k.tag_id <> existing.id THEN 'key_points_to_other_tag'
           ELSE 'key_is_not_primary'
       END AS conflict_type,
       existing.tag_key AS existing_tag_key,
       k.tag_id AS key_tag_id,
       k.key_type AS key_type
FROM expected
LEFT JOIN canonical_card_tags existing ON existing.tag_key = expected.tag_key
JOIN canonical_card_tag_keys k ON k.alias_key = expected.tag_key
WHERE existing.id IS NULL OR k.tag_id <> existing.id OR k.key_type <> 'primary'
UNION ALL
SELECT expected.tag_key,
       'primary_key_under_other_name' AS conflict_type,
       existing.tag_key AS existing_tag_key,
       p.tag_id AS key_tag_id,
       p.key_type AS key_type
FROM expected
JOIN canonical_card_tags existing ON existing.tag_key = expected.tag_key
JOIN canonical_card_tag_keys p
  ON p.tag_id = existing.id AND p.key_type = 'primary' AND p.alias_key <> expected.tag_key
ORDER BY tag_key, conflict_type;

-- 9. Postflight after Flyway completes:
-- - flyway_schema_history ends with V35 and success = true;
-- - all three trigram indexes exist and indisvalid = true (step 4);
-- - every constraint below exists;
-- - the V22/V23 queries from steps 5 and 7 return zero over-limit/blank rows;
-- - step 8 returns zero hyphenated, invalid or colliding keys;
-- - step 10 shows all expected tables and single-label columns;
-- - step 11 shows all V29/V31/V32 indexes valid;
-- - steps 12-13 return zero invalid color identities and outbox payloads;
-- - step 14 shows V34 columns and no remaining V33 hyphenated keys;
-- - step 15 shows the 15 seeded V35 tags and primary keys with zero aliases.
SELECT conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE conname IN (
    'decks_published_public_check',
    'card_deck_quantity_max_check',
    'chk_cards_color_identity_compact',
    'ck_canonical_card_tag_audit_target_type',
    'ck_canonical_card_tags_tag_key_normalized',
    'ck_canonical_card_tag_keys_normalized',
    'ck_canonical_card_tag_proposals_key',
    'ck_tagging_vocabulary_gaps_suggested_key',
    'ck_tagging_runs_completion',
    'ck_tagging_runs_error_code',
    'ck_tagging_runs_checkpoint',
    'ck_tagging_run_items_identity',
    'ck_tagging_run_items_error',
    'ck_tag_recommendations_identity',
    'ck_tag_recommendations_review_state',
    'ck_tagging_vocabulary_gaps_identity',
    'auth_email_outbox_type_purpose_check',
    'auth_email_outbox_payload_check'
)
ORDER BY conname;

-- 10. V26/V27/V28/V29/V32 tables and single-label columns exist after migration.
SELECT to_regclass('canonical_card_tags') AS canonical_card_tags,
       to_regclass('canonical_card_tag_keys') AS canonical_card_tag_keys,
       to_regclass('canonical_card_tag_assignments') AS canonical_card_tag_assignments,
       to_regclass('canonical_card_tag_proposals') AS canonical_card_tag_proposals,
       to_regclass('canonical_card_tag_audit') AS canonical_card_tag_audit,
       to_regclass('tagger_import_runs') AS tagger_import_runs,
       to_regclass('tagger_import_tags') AS tagger_import_tags,
       to_regclass('tagger_import_evidence') AS tagger_import_evidence,
       to_regclass('tagger_canonical_tag_mappings') AS tagger_canonical_tag_mappings,
       to_regclass('tagging_vocabulary_snapshots') AS tagging_vocabulary_snapshots,
       to_regclass('tagging_runs') AS tagging_runs,
       to_regclass('tagging_run_items') AS tagging_run_items,
       to_regclass('tag_recommendations') AS tag_recommendations,
       to_regclass('tagging_vocabulary_gaps') AS tagging_vocabulary_gaps,
       to_regclass('auth_email_outbox') AS auth_email_outbox;

SELECT table_name,
       bool_or(column_name = 'label') AS has_label,
       bool_or(column_name = 'label_es') AS has_label_es,
       bool_or(column_name = 'label_en') AS has_label_en
FROM information_schema.columns
WHERE table_schema = current_schema()
  AND table_name IN ('canonical_card_tags', 'canonical_card_tag_proposals')
GROUP BY table_name
ORDER BY table_name;

-- 11. V29/V31/V32 indexes exist and are valid after migration.
SELECT c.relname AS index_name,
       i.indisvalid,
       i.indisready
FROM pg_class c
JOIN pg_index i ON i.indexrelid = c.oid
WHERE c.relname IN (
    'idx_tagging_runs_started',
    'uq_tagging_run_items_oracle',
    'uq_tagging_run_items_fallback',
    'idx_tagging_run_items_failed',
    'idx_tag_recommendations_queue',
    'idx_tag_recommendations_run',
    'idx_tag_recommendations_tag',
    'uq_tag_recommendations_pending_oracle',
    'uq_tag_recommendations_pending_fallback',
    'idx_tagging_vocabulary_gaps_run',
    'idx_tagging_vocabulary_gaps_oracle',
    'idx_tagging_vocabulary_gaps_fallback',
    'idx_auth_email_outbox_due',
    'idx_auth_email_outbox_expiry',
    'idx_cards_text_trgm',
    'idx_decks_name_trgm'
)
ORDER BY c.relname;

-- 12. V30 postflight: cards.color_identity is null or compact W/U/B/R/G.
SELECT COUNT(*) FILTER (
           WHERE color_identity IS NOT NULL AND color_identity !~ '^[WUBRG]*$'
       ) AS invalid_color_identity
FROM cards;

-- 13. V32 postflight: outbox payload invariants hold.
SELECT COUNT(*) FILTER (
           WHERE status = 'DEAD'
             AND (recipient IS NOT NULL OR encrypted_token IS NOT NULL OR token_expires_at IS NOT NULL)
       ) AS invalid_dead_payload,
       COUNT(*) FILTER (WHERE status <> 'DEAD' AND recipient IS NULL) AS missing_recipient
FROM auth_email_outbox;

-- 14. V33/V34 postflight: no hyphenated tag key remains and the new run
-- checkpoint/error columns exist.
SELECT COUNT(*) FILTER (WHERE position('-' in key) > 0) AS remaining_hyphenated_keys
FROM (
    SELECT tag_key AS key FROM canonical_card_tags
    UNION ALL
    SELECT alias_key FROM canonical_card_tag_keys
    UNION ALL
    SELECT proposed_key FROM canonical_card_tag_proposals
    UNION ALL
    SELECT suggested_key FROM tagging_vocabulary_gaps WHERE suggested_key IS NOT NULL
) keys;

SELECT column_name, data_type
FROM information_schema.columns
WHERE table_schema = current_schema()
  AND table_name = 'tagging_runs'
  AND column_name IN ('error_code', 'checkpoint_oracle_id', 'checkpoint_card_id')
ORDER BY column_name;

-- 15. V35 postflight: expected all 15 rows active_public = true,
-- has_matching_primary_key = true, conflicting_key = false and
-- alias_keys_on_tag = 0. Any false/true mismatch is a visible failure.
SELECT expected.tag_key,
       (t.id IS NOT NULL) AS tag_exists,
       COALESCE(t.status = 'active' AND t.visibility = 'public' AND t.merged_into_id IS NULL, false)
           AS active_public,
       EXISTS (
           SELECT 1
           FROM canonical_card_tag_keys k
           WHERE k.alias_key = expected.tag_key
             AND k.key_type = 'primary'
             AND k.tag_id = t.id
       ) AS has_matching_primary_key,
       EXISTS (
           SELECT 1
           FROM canonical_card_tag_keys k
           WHERE k.alias_key = expected.tag_key
             AND (t.id IS NULL OR k.tag_id <> t.id OR k.key_type <> 'primary')
       ) AS conflicting_key,
       (SELECT count(*)
        FROM canonical_card_tag_keys a
        WHERE a.tag_id = t.id AND a.key_type = 'alias') AS alias_keys_on_tag
FROM (
    VALUES
        ('mana_ramp'), ('draw_cards'), ('loot_cards'), ('rummage_cards'),
        ('create_creature_tokens'), ('create_treasure_tokens'), ('copy_creature'),
        ('remove_creature'), ('gain_life'), ('tap_opponent_lands'), ('any_creature_dies'),
        ('creature_you_control_dies'), ('opponent_creature_dies'),
        ('opponent_land_taps_for_mana'), ('artifact_affinity')
) expected(tag_key)
LEFT JOIN canonical_card_tags t ON t.tag_key = expected.tag_key
ORDER BY expected.tag_key;
