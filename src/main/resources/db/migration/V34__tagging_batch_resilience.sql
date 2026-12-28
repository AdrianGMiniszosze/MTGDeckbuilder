-- Harden tagging runs for streaming checkpoints, top-level failure reasons and
-- provider usage accounting. Legacy failed runs get a stable error code so the
-- new completion invariant can be enforced without rewriting history.
ALTER TABLE tagging_runs
    ADD COLUMN error_code TEXT,
    ADD COLUMN checkpoint_oracle_id UUID,
    ADD COLUMN checkpoint_card_id BIGINT;

UPDATE tagging_runs
SET error_code = 'LEGACY_FAILURE'
WHERE status = 'failed' AND error_code IS NULL;

ALTER TABLE tagging_runs
    ADD CONSTRAINT ck_tagging_runs_error_code CHECK (
        (status = 'failed' AND error_code IS NOT NULL AND length(btrim(error_code)) > 0)
        OR (status <> 'failed' AND error_code IS NULL)
    );
ALTER TABLE tagging_runs
    ADD CONSTRAINT ck_tagging_runs_checkpoint CHECK (
        (checkpoint_oracle_id IS NULL OR checkpoint_card_id IS NOT NULL)
        AND (checkpoint_card_id IS NULL OR checkpoint_card_id > 0)
    );
