-- Align canonical card tag keys with the approved playbook v0.2 convention:
-- lowercase underscore slugs such as draw_cards and mana_ramp.
-- Legacy hyphen keys are normalized forward; collisions abort instead of
-- silently merging unrelated tags, aliases, proposals or vocabulary gaps.
ALTER TABLE canonical_card_tag_keys
    DROP CONSTRAINT ck_canonical_card_tag_keys_normalized;
ALTER TABLE canonical_card_tag_proposals
    DROP CONSTRAINT ck_canonical_card_tag_proposals_key;
ALTER TABLE tagging_vocabulary_gaps
    DROP CONSTRAINT tagging_vocabulary_gaps_suggested_key_check;

DO $$
DECLARE
    collisions TEXT;
BEGIN
    SELECT string_agg(key, ', ' ORDER BY key) INTO collisions
    FROM (
        SELECT replace(alias_key, '-', '_') AS key
        FROM canonical_card_tag_keys
        GROUP BY 1
        HAVING count(*) > 1
    ) duplicate_keys;
    IF collisions IS NOT NULL THEN
        RAISE EXCEPTION 'V33 canonical card tag key collision after hyphen normalization: %', collisions;
    END IF;

    SELECT string_agg(key, ', ' ORDER BY key) INTO collisions
    FROM (
        SELECT replace(tag_key, '-', '_') AS key
        FROM canonical_card_tags
        GROUP BY 1
        HAVING count(*) > 1
    ) duplicate_keys;
    IF collisions IS NOT NULL THEN
        RAISE EXCEPTION 'V33 canonical card tag key collision after hyphen normalization: %', collisions;
    END IF;
END $$;

UPDATE canonical_card_tags
SET tag_key = replace(tag_key, '-', '_')
WHERE position('-' in tag_key) > 0;

UPDATE canonical_card_tag_keys
SET alias_key = replace(alias_key, '-', '_')
WHERE position('-' in alias_key) > 0;

UPDATE canonical_card_tag_proposals
SET proposed_key = replace(proposed_key, '-', '_')
WHERE position('-' in proposed_key) > 0;

UPDATE tagging_vocabulary_gaps
SET suggested_key = replace(suggested_key, '-', '_')
WHERE suggested_key IS NOT NULL AND position('-' in suggested_key) > 0;

ALTER TABLE canonical_card_tags
    ADD CONSTRAINT ck_canonical_card_tags_tag_key_normalized CHECK (
        tag_key = lower(btrim(tag_key)) AND tag_key ~ '^[a-z0-9]+(_[a-z0-9]+)*$'
    );
ALTER TABLE canonical_card_tag_keys
    ADD CONSTRAINT ck_canonical_card_tag_keys_normalized CHECK (
        alias_key = lower(btrim(alias_key)) AND alias_key ~ '^[a-z0-9]+(_[a-z0-9]+)*$'
    );
ALTER TABLE canonical_card_tag_proposals
    ADD CONSTRAINT ck_canonical_card_tag_proposals_key CHECK (
        proposed_key = lower(btrim(proposed_key))
        AND proposed_key ~ '^[a-z0-9]+(_[a-z0-9]+)*$'
    );
ALTER TABLE tagging_vocabulary_gaps
    ADD CONSTRAINT ck_tagging_vocabulary_gaps_suggested_key CHECK (
        suggested_key IS NULL OR (
            length(suggested_key) <= 100
            AND suggested_key = lower(btrim(suggested_key))
            AND suggested_key ~ '^[a-z0-9]+(_[a-z0-9]+)*$'
        )
    );
