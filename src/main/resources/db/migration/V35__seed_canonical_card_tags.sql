-- Seed the approved canonical card-tag vocabulary v0.2 deterministically.
-- Source of truth: docs/card-tags-playbook-v0.2.md section 3 (15 keys).
-- No Tagger, LLM, snapshots, assignments, proposals, aliases or vocabulary gaps.
DROP TABLE IF EXISTS v35_canonical_card_tag_seed;
CREATE TEMP TABLE v35_canonical_card_tag_seed (
    id UUID PRIMARY KEY,
    tag_key TEXT NOT NULL UNIQUE,
    label TEXT NOT NULL,
    definition TEXT NOT NULL,
    family TEXT NOT NULL
);

INSERT INTO v35_canonical_card_tag_seed (id, tag_key, label, definition, family)
VALUES
    ('36c128a6-f4b2-5a36-9c1a-124334cb1882', 'mana_ramp', 'Mana ramp', 'Applies when the card lets its controller or a player on their team access more mana, or access it earlier than playing only one land per turn. This includes repeatable mana sources, one-shot rituals, extra land drops, and resources obtained through tokens the card itself creates, such as Treasures. Do not apply merely for producing mana at the normal rate without acceleration, for being an artifact or land by type, or when the extra mana benefits only an opponent.', 'effect'),
    ('909c17a2-894e-5850-afd5-8f83e8642926', 'draw_cards', 'Draw cards', 'Applies when the card causes a player to draw one or more cards without an attached discard in the same ability or effect. Do not apply for looking at cards without drawing, discarding without drawing, or the draw that is part of loot_cards or rummage_cards.', 'effect'),
    ('5af79c4a-fa3f-5467-b8a8-0b8f787964fe', 'loot_cards', 'Loot cards', 'Applies when the card causes a player to draw one or more cards and then discard as card selection or filtering within the same ability or effect. Do not apply when the discard comes before the draw (rummage_cards), or when the card only draws or only discards.', 'effect'),
    ('3d409c38-3ee6-567e-8032-657ad6dbc7d1', 'rummage_cards', 'Rummage cards', 'Applies when the card causes a player to discard and then draw as card selection or filtering within the same ability or effect, including when discarding is a cost of the ability that then draws. Do not apply when the draw comes before the discard (loot_cards), or when the card only draws or only discards.', 'effect'),
    ('d0f7cc53-4a50-524c-ae5c-e0826ed149a8', 'create_creature_tokens', 'Create creature tokens', 'Applies when the card creates one or more creature tokens with fixed characteristics defined by its text. Do not apply merely for having a creature subtype, for creating only noncreature tokens, or for tokens that copy a creature (use copy_creature). If a card creates fixed tokens and also a token copy of a creature, it can receive both tags.', 'effect'),
    ('3d49276f-3e49-50e0-bb20-6f55334e82cc', 'create_treasure_tokens', 'Create Treasure tokens', 'Applies when the card creates one or more Treasure tokens, either directly or through an ability granted to a token it creates. Do not apply merely for producing mana without creating Treasures, or for creating other noncreature tokens.', 'effect'),
    ('ddd51075-31df-5963-b5e0-925667d8acdc', 'copy_creature', 'Copy creature', 'Applies when the card creates a token copy of a creature, a creature card, or a creature spell, or causes a permanent to become a copy of a creature, even if temporary. Do not apply to creature tokens with fixed characteristics (create_creature_tokens), or when the card copies an instant, sorcery, or other noncreature spell, or copies a noncreature permanent.', 'effect'),
    ('aec82fa0-77a9-5b6b-a66e-3ccd9f5130df', 'remove_creature', 'Remove creature', 'Applies when the card can remove a creature from the battlefield through destruction, exile, sacrifice, damage, -X/-X, or fight that can kill it. Do not apply for returning a creature to its owner''s hand, tapping it, preventing it from attacking or blocking, or reducing power or toughness without the possibility of removing it.', 'effect'),
    ('8ab133e7-c827-514c-930f-65747bb528d2', 'gain_life', 'Gain life', 'Applies when the card''s text causes its controller or a player on their team to gain life, even as a secondary or conditional effect; this includes Swords to Plowshares because it can benefit you if you exile your own creature. Do not apply when only an opponent gains life, or for lifelink or other keywords, increasing toughness, preventing damage, or preventing life loss without gaining life. If a card has lifelink and explicit life-gain text, assign gain_life once; the double life-gain event under the rules does not duplicate the tag.', 'effect'),
    ('c94e99ac-c9ae-57ff-a89b-33e07b0d0fbd', 'tap_opponent_lands', 'Tap opponent lands', 'Applies when the card taps one or more lands controlled by an opponent, even as a conditional effect. Do not apply to your own lands, to producing mana, or to destroying lands, preventing them from untapping, or restricting their mana production unless the text also taps them.', 'effect'),
    ('faf0cc57-4454-59fb-b8fa-034174d9b9f3', 'any_creature_dies', 'Any creature dies', 'Applies when the effect triggers on or depends on one or more creatures dying without restricting the dying creature to those controlled by you or an opponent. This includes "a creature dies", "another creature dies", and "this creature or another creature dies". Do not apply to effects that trigger only when the card itself dies or to effects limited to creatures controlled by you or an opponent.', 'condition'),
    ('38e6e4b2-1c0a-5bbc-8365-7e5514c7ef9c', 'creature_you_control_dies', 'Creature you control dies', 'Applies when the effect triggers on or depends on a creature controlled by you or a player on your team dying. This includes "a creature you control dies" and "this creature or another creature you control dies". Do not apply to effects that trigger only when the card itself dies, to effects that care about creatures regardless of controller, or to effects limited to creatures controlled by an opponent.', 'condition'),
    ('6ee17bba-279d-5273-a926-315d97f2146b', 'opponent_creature_dies', 'Opponent creature dies', 'Applies when the effect triggers on or depends on a creature controlled by an opponent dying. Do not apply to effects that care about creatures regardless of controller or to creatures controlled by you or your team.', 'condition'),
    ('417a078f-9576-524a-a98e-d659c2d7ee44', 'opponent_land_taps_for_mana', 'Opponent land taps for mana', 'Applies when the effect triggers when a land an opponent controls is tapped to produce mana; it includes wording about "a player" if it can trigger for an opponent. Do not apply to any tap that is not for mana, or to entering-the-battlefield or casting events.', 'condition'),
    ('88b07b9c-faa1-5ff8-a9c9-1f1aa7aab343', 'artifact_affinity', 'Artifact affinity', 'Applies when the card''s cost or effect explicitly depends on controlling, counting, or using artifacts: Metalcraft, affinity, costs that tap or sacrifice artifacts, and triggers for casting or artifacts entering. Do not apply merely for being an artifact or for an unrelated ability.', 'affinity');

-- Abort instead of overwriting if an existing key was edited with different
-- canonical fields or is not active/public.
DO $$
DECLARE
    conflicts TEXT;
BEGIN
    SELECT string_agg(
               format('%s (family=%s, visibility=%s, status=%s)',
                      expected.tag_key, existing.family, existing.visibility, existing.status),
               ', ' ORDER BY expected.tag_key)
    INTO conflicts
    FROM v35_canonical_card_tag_seed expected
    JOIN canonical_card_tags existing ON existing.tag_key = expected.tag_key
    WHERE existing.family IS DISTINCT FROM expected.family
       OR existing.label IS DISTINCT FROM expected.label
       OR existing.definition IS DISTINCT FROM expected.definition
       OR existing.visibility IS DISTINCT FROM 'public'
       OR existing.status IS DISTINCT FROM 'active';
    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION 'V35 canonical card tag conflict for existing key(s): %', conflicts;
    END IF;

    SELECT string_agg(expected.tag_key, ', ' ORDER BY expected.tag_key)
    INTO conflicts
    FROM v35_canonical_card_tag_seed expected
    JOIN canonical_card_tags existing ON existing.tag_key = expected.tag_key
    JOIN canonical_card_tag_keys key ON key.alias_key = expected.tag_key
    WHERE key.tag_id <> existing.id OR key.key_type <> 'primary';
    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION 'V35 canonical card tag key registry conflict for key(s): %', conflicts;
    END IF;
END
$$;

INSERT INTO canonical_card_tags (
    id, tag_key, label, definition, family, visibility, status, merged_into_id,
    version, created_by, updated_by, created_at, updated_at
)
VALUES
    ('36c128a6-f4b2-5a36-9c1a-124334cb1882', 'mana_ramp', 'Mana ramp', 'Applies when the card lets its controller or a player on their team access more mana, or access it earlier than playing only one land per turn. This includes repeatable mana sources, one-shot rituals, extra land drops, and resources obtained through tokens the card itself creates, such as Treasures. Do not apply merely for producing mana at the normal rate without acceleration, for being an artifact or land by type, or when the extra mana benefits only an opponent.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('909c17a2-894e-5850-afd5-8f83e8642926', 'draw_cards', 'Draw cards', 'Applies when the card causes a player to draw one or more cards without an attached discard in the same ability or effect. Do not apply for looking at cards without drawing, discarding without drawing, or the draw that is part of loot_cards or rummage_cards.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('5af79c4a-fa3f-5467-b8a8-0b8f787964fe', 'loot_cards', 'Loot cards', 'Applies when the card causes a player to draw one or more cards and then discard as card selection or filtering within the same ability or effect. Do not apply when the discard comes before the draw (rummage_cards), or when the card only draws or only discards.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('3d409c38-3ee6-567e-8032-657ad6dbc7d1', 'rummage_cards', 'Rummage cards', 'Applies when the card causes a player to discard and then draw as card selection or filtering within the same ability or effect, including when discarding is a cost of the ability that then draws. Do not apply when the draw comes before the discard (loot_cards), or when the card only draws or only discards.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('d0f7cc53-4a50-524c-ae5c-e0826ed149a8', 'create_creature_tokens', 'Create creature tokens', 'Applies when the card creates one or more creature tokens with fixed characteristics defined by its text. Do not apply merely for having a creature subtype, for creating only noncreature tokens, or for tokens that copy a creature (use copy_creature). If a card creates fixed tokens and also a token copy of a creature, it can receive both tags.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('3d49276f-3e49-50e0-bb20-6f55334e82cc', 'create_treasure_tokens', 'Create Treasure tokens', 'Applies when the card creates one or more Treasure tokens, either directly or through an ability granted to a token it creates. Do not apply merely for producing mana without creating Treasures, or for creating other noncreature tokens.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('ddd51075-31df-5963-b5e0-925667d8acdc', 'copy_creature', 'Copy creature', 'Applies when the card creates a token copy of a creature, a creature card, or a creature spell, or causes a permanent to become a copy of a creature, even if temporary. Do not apply to creature tokens with fixed characteristics (create_creature_tokens), or when the card copies an instant, sorcery, or other noncreature spell, or copies a noncreature permanent.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('aec82fa0-77a9-5b6b-a66e-3ccd9f5130df', 'remove_creature', 'Remove creature', 'Applies when the card can remove a creature from the battlefield through destruction, exile, sacrifice, damage, -X/-X, or fight that can kill it. Do not apply for returning a creature to its owner''s hand, tapping it, preventing it from attacking or blocking, or reducing power or toughness without the possibility of removing it.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('8ab133e7-c827-514c-930f-65747bb528d2', 'gain_life', 'Gain life', 'Applies when the card''s text causes its controller or a player on their team to gain life, even as a secondary or conditional effect; this includes Swords to Plowshares because it can benefit you if you exile your own creature. Do not apply when only an opponent gains life, or for lifelink or other keywords, increasing toughness, preventing damage, or preventing life loss without gaining life. If a card has lifelink and explicit life-gain text, assign gain_life once; the double life-gain event under the rules does not duplicate the tag.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('c94e99ac-c9ae-57ff-a89b-33e07b0d0fbd', 'tap_opponent_lands', 'Tap opponent lands', 'Applies when the card taps one or more lands controlled by an opponent, even as a conditional effect. Do not apply to your own lands, to producing mana, or to destroying lands, preventing them from untapping, or restricting their mana production unless the text also taps them.', 'effect', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('faf0cc57-4454-59fb-b8fa-034174d9b9f3', 'any_creature_dies', 'Any creature dies', 'Applies when the effect triggers on or depends on one or more creatures dying without restricting the dying creature to those controlled by you or an opponent. This includes "a creature dies", "another creature dies", and "this creature or another creature dies". Do not apply to effects that trigger only when the card itself dies or to effects limited to creatures controlled by you or an opponent.', 'condition', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('38e6e4b2-1c0a-5bbc-8365-7e5514c7ef9c', 'creature_you_control_dies', 'Creature you control dies', 'Applies when the effect triggers on or depends on a creature controlled by you or a player on your team dying. This includes "a creature you control dies" and "this creature or another creature you control dies". Do not apply to effects that trigger only when the card itself dies, to effects that care about creatures regardless of controller, or to effects limited to creatures controlled by an opponent.', 'condition', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('6ee17bba-279d-5273-a926-315d97f2146b', 'opponent_creature_dies', 'Opponent creature dies', 'Applies when the effect triggers on or depends on a creature controlled by an opponent dying. Do not apply to effects that care about creatures regardless of controller or to creatures controlled by you or your team.', 'condition', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('417a078f-9576-524a-a98e-d659c2d7ee44', 'opponent_land_taps_for_mana', 'Opponent land taps for mana', 'Applies when the effect triggers when a land an opponent controls is tapped to produce mana; it includes wording about "a player" if it can trigger for an opponent. Do not apply to any tap that is not for mana, or to entering-the-battlefield or casting events.', 'condition', 'public', 'active', NULL, 1, 'system', 'system', now(), now()),
    ('88b07b9c-faa1-5ff8-a9c9-1f1aa7aab343', 'artifact_affinity', 'Artifact affinity', 'Applies when the card''s cost or effect explicitly depends on controlling, counting, or using artifacts: Metalcraft, affinity, costs that tap or sacrifice artifacts, and triggers for casting or artifacts entering. Do not apply merely for being an artifact or for an unrelated ability.', 'affinity', 'public', 'active', NULL, 1, 'system', 'system', now(), now())
ON CONFLICT (tag_key) DO NOTHING;

-- Register only the 15 primary keys; the seed creates no alias rows.
INSERT INTO canonical_card_tag_keys (alias_key, tag_id, key_type, created_by, created_at)
SELECT seed.tag_key, existing.id, 'primary', 'system', now()
FROM v35_canonical_card_tag_seed seed
JOIN canonical_card_tags existing ON existing.tag_key = seed.tag_key
ON CONFLICT (alias_key) DO NOTHING;

DROP TABLE v35_canonical_card_tag_seed;
