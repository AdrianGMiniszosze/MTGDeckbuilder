-- Canonical card tags are separate from the legacy tags/card_tag tables.
-- Public identities are stable UUIDs; aliases (including merged keys) resolve
-- through one unique registry so key collisions cannot create ambiguity.
CREATE TABLE canonical_card_tags (
    id              UUID PRIMARY KEY,
    tag_key         TEXT NOT NULL UNIQUE,
    label_es        TEXT NOT NULL,
    label_en        TEXT NOT NULL,
    definition      TEXT NOT NULL,
    family          TEXT NOT NULL CHECK (family IN ('effect', 'condition', 'affinity')),
    visibility      TEXT NOT NULL CHECK (visibility IN ('public', 'internal')),
    status          TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'merged')),
    merged_into_id  UUID REFERENCES canonical_card_tags(id),
    version         BIGINT NOT NULL DEFAULT 1 CHECK (version > 0),
    created_by      TEXT NOT NULL,
    updated_by      TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_canonical_card_tags_merge_state CHECK (
        (status = 'active' AND merged_into_id IS NULL)
        OR (status = 'merged' AND merged_into_id IS NOT NULL AND merged_into_id <> id)
    )
);

CREATE TABLE canonical_card_tag_keys (
    alias_key   TEXT NOT NULL,
    tag_id      UUID NOT NULL REFERENCES canonical_card_tags(id),
    key_type    TEXT NOT NULL CHECK (key_type IN ('primary', 'alias')),
    created_by  TEXT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_canonical_card_tag_keys_alias_key PRIMARY KEY (alias_key),
    CONSTRAINT ck_canonical_card_tag_keys_normalized CHECK (
        alias_key = lower(btrim(alias_key)) AND alias_key ~ '^[a-z0-9]+(-[a-z0-9]+)*$'
    )
);
CREATE UNIQUE INDEX uq_canonical_card_tag_keys_primary
    ON canonical_card_tag_keys(tag_id) WHERE key_type = 'primary';
CREATE INDEX idx_canonical_card_tag_keys_tag ON canonical_card_tag_keys(tag_id);

CREATE TABLE canonical_card_tag_assignments (
    id                  UUID PRIMARY KEY,
    tag_id              UUID NOT NULL REFERENCES canonical_card_tags(id),
    oracle_id           UUID,
    fallback_card_id    BIGINT REFERENCES cards(id) ON DELETE CASCADE,
    intensity           TEXT NOT NULL CHECK (intensity IN ('strong', 'medium', 'weak')),
    confidence          TEXT NOT NULL CHECK (confidence IN ('high', 'medium', 'low')),
    source              TEXT NOT NULL CHECK (source IN ('manual', 'admin', 'heuristic', 'ai_text', 'ai_vision')),
    evidence            TEXT,
    vocabulary_version  BIGINT NOT NULL DEFAULT 1 CHECK (vocabulary_version > 0),
    model_version       TEXT,
    playbook_version    TEXT,
    is_locked           BOOLEAN NOT NULL DEFAULT FALSE,
    created_by          TEXT NOT NULL,
    updated_by          TEXT NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_canonical_card_tag_assignment_subject CHECK (
        (oracle_id IS NOT NULL AND fallback_card_id IS NULL)
        OR (oracle_id IS NULL AND fallback_card_id IS NOT NULL)
    )
);
CREATE UNIQUE INDEX uq_canonical_card_tag_assignments_oracle
    ON canonical_card_tag_assignments(tag_id, oracle_id) WHERE oracle_id IS NOT NULL;
CREATE UNIQUE INDEX uq_canonical_card_tag_assignments_fallback
    ON canonical_card_tag_assignments(tag_id, fallback_card_id) WHERE fallback_card_id IS NOT NULL;
CREATE INDEX idx_canonical_card_tag_assignments_oracle
    ON canonical_card_tag_assignments(oracle_id) WHERE oracle_id IS NOT NULL;
CREATE INDEX idx_canonical_card_tag_assignments_fallback
    ON canonical_card_tag_assignments(fallback_card_id) WHERE fallback_card_id IS NOT NULL;

CREATE TABLE canonical_card_tag_proposals (
    id                  UUID PRIMARY KEY,
    proposed_key        TEXT NOT NULL,
    label_es            TEXT NOT NULL,
    label_en            TEXT NOT NULL,
    definition          TEXT NOT NULL,
    family              TEXT NOT NULL CHECK (family IN ('effect', 'condition', 'affinity')),
    visibility          TEXT NOT NULL CHECK (visibility IN ('public', 'internal')),
    status              TEXT NOT NULL DEFAULT 'pending'
                        CHECK (status IN ('pending', 'approved', 'rejected', 'merged')),
    created_by          TEXT NOT NULL,
    reviewed_by         TEXT,
    merged_into_tag_id  UUID REFERENCES canonical_card_tags(id),
    review_note         TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    reviewed_at         TIMESTAMPTZ,
    CONSTRAINT ck_canonical_card_tag_proposals_key CHECK (
        proposed_key = lower(btrim(proposed_key))
        AND proposed_key ~ '^[a-z0-9]+(-[a-z0-9]+)*$'
    ),
    CONSTRAINT ck_canonical_card_tag_proposals_merge_state CHECK (
        (status = 'merged' AND merged_into_tag_id IS NOT NULL)
        OR (status <> 'merged' AND merged_into_tag_id IS NULL)
    )
);
CREATE INDEX idx_canonical_card_tag_proposals_status_created
    ON canonical_card_tag_proposals(status, created_at, id);

CREATE TABLE canonical_card_tag_audit (
    id          UUID PRIMARY KEY,
    actor       TEXT NOT NULL,
    action      TEXT NOT NULL,
    target_type TEXT NOT NULL CHECK (target_type IN ('tag', 'assignment', 'proposal', 'alias')),
    target_id   UUID NOT NULL,
    details     JSONB NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(details) = 'object'),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_canonical_card_tag_audit_target
    ON canonical_card_tag_audit(target_type, target_id, created_at DESC);
