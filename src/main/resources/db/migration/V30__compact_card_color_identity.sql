UPDATE cards AS c
SET color_identity = COALESCE(
    (
        SELECT string_agg(cci.color::text, '' ORDER BY
            CASE cci.color
                WHEN 'W' THEN 1
                WHEN 'U' THEN 2
                WHEN 'B' THEN 3
                WHEN 'R' THEN 4
                WHEN 'G' THEN 5
            END)
        FROM card_color_identity AS cci
        WHERE cci.card_id = c.id
    ),
    CASE
        WHEN c.color_identity IS NULL THEN NULL
        ELSE NULLIF(regexp_replace(upper(c.color_identity), '[^WUBRG]', '', 'g'), '')
    END
);

ALTER TABLE cards
    ADD CONSTRAINT chk_cards_color_identity_compact
    CHECK (color_identity IS NULL OR color_identity ~ '^[WUBRG]*$');
