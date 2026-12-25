ALTER TABLE canonical_card_tags
    RENAME COLUMN label_en TO label;
ALTER TABLE canonical_card_tags
    DROP COLUMN label_es;

ALTER TABLE canonical_card_tag_proposals
    RENAME COLUMN label_en TO label;
ALTER TABLE canonical_card_tag_proposals
    DROP COLUMN label_es;
