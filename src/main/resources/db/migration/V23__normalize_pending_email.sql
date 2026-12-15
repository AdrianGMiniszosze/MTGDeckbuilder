-- Normalize emails staged before V17's case-insensitive identity rule.
UPDATE users
   SET pending_email = lower(btrim(pending_email))
 WHERE pending_email IS NOT NULL
   AND pending_email <> lower(btrim(pending_email));

UPDATE account_action_tokens
   SET context = lower(btrim(context))
 WHERE purpose = 'EMAIL_CHANGE'
   AND context IS NOT NULL
   AND context <> lower(btrim(context));
