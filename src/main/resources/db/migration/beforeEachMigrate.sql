-- Pre-migration guard for the immutable V33 and V35 migrations.
-- Aborts before either migration runs when normalized tag keys collide across
-- canonical_card_tags and canonical_card_tag_keys, or when an approved v0.2 key
-- is already registered to another tag or under a different primary key.
DO $$
DECLARE
    collisions TEXT;
    conflicts TEXT;
BEGIN
    IF to_regclass('canonical_card_tags') IS NOT NULL
       AND to_regclass('canonical_card_tag_keys') IS NOT NULL THEN
        SELECT string_agg(
                   format('%s (tag_key=%s, alias_key=%s)', normalized_key, tag_key, alias_key),
                   ', ' ORDER BY normalized_key, alias_key)
        INTO collisions
        FROM (
            SELECT replace(t.tag_key, '-', '_') AS normalized_key,
                   t.tag_key,
                   k.alias_key
            FROM canonical_card_tags t
            JOIN canonical_card_tag_keys k
              ON replace(k.alias_key, '-', '_') = replace(t.tag_key, '-', '_')
            WHERE NOT (k.key_type = 'primary' AND k.tag_id = t.id)
        ) cross_collisions;
        IF collisions IS NOT NULL THEN
            RAISE EXCEPTION 'V33 canonical card tag key collision across canonical_card_tags and canonical_card_tag_keys after hyphen normalization: %', collisions;
        END IF;

        SELECT string_agg(conflicted.tag_key, ', ' ORDER BY conflicted.tag_key)
        INTO conflicts
        FROM (
            SELECT DISTINCT expected.tag_key
            FROM (
                VALUES
                    ('mana_ramp'), ('draw_cards'), ('loot_cards'), ('rummage_cards'),
                    ('create_creature_tokens'), ('create_treasure_tokens'), ('copy_creature'),
                    ('remove_creature'), ('gain_life'), ('tap_opponent_lands'),
                    ('any_creature_dies'), ('creature_you_control_dies'), ('opponent_creature_dies'),
                    ('opponent_land_taps_for_mana'), ('artifact_affinity')
            ) AS expected(tag_key)
            LEFT JOIN canonical_card_tags existing ON existing.tag_key = expected.tag_key
            WHERE EXISTS (
                SELECT 1
                FROM canonical_card_tag_keys key
                WHERE key.alias_key = expected.tag_key
                  AND (existing.id IS NULL OR key.tag_id <> existing.id OR key.key_type <> 'primary')
            )
            OR EXISTS (
                SELECT 1
                FROM canonical_card_tag_keys primary_key
                WHERE existing.id IS NOT NULL
                  AND primary_key.tag_id = existing.id
                  AND primary_key.key_type = 'primary'
                  AND primary_key.alias_key <> expected.tag_key
            )
        ) conflicted;
        IF conflicts IS NOT NULL THEN
            RAISE EXCEPTION 'V35 canonical card tag key registry conflict for key(s): %', conflicts;
        END IF;
    END IF;
END
$$;
