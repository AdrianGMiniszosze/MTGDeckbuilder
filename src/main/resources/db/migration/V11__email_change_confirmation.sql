-- Email changes are a two-step opt-in: the account keeps its current verified
-- address until the user proves control of the new one. The pending address and
-- the token context are stored separately so an old token cannot confirm a
-- newer request.
ALTER TABLE users
    ADD COLUMN pending_email TEXT;

COMMENT ON COLUMN users.pending_email IS
    'Address awaiting email-change confirmation; users.email remains the verified identity until then.';

-- The context binds a single-use token to the value it authorizes. Existing
-- purposes keep it NULL; email changes store the target address.
ALTER TABLE account_action_tokens
    ADD COLUMN context TEXT;

ALTER TABLE account_action_tokens
    DROP CONSTRAINT account_action_tokens_purpose_check;

ALTER TABLE account_action_tokens
    ADD CONSTRAINT account_action_tokens_purpose_check
    CHECK (purpose IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET', 'EMAIL_CHANGE'));

COMMENT ON COLUMN account_action_tokens.context IS
    'Purpose-specific value bound to the token; email changes store the pending address.';
