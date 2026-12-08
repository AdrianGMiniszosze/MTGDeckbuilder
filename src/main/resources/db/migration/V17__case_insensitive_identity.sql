-- Case-insensitive identities.
--
-- Emails are stored in lower case; usernames keep their display casing but are
-- unique and looked up ignoring case. The DO block refuses to continue when
-- existing rows would collapse, instead of losing or merging accounts.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM users GROUP BY lower(btrim(email)) HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'V17: duplicate emails differ only by case or surrounding spaces; resolve them before migrating';
    END IF;
    IF EXISTS (
        SELECT 1 FROM users GROUP BY lower(btrim(username)) HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'V17: duplicate usernames differ only by case or surrounding spaces; resolve them before migrating';
    END IF;
END $$;

UPDATE users SET email = lower(btrim(email)) WHERE email <> lower(btrim(email));
UPDATE users SET username = btrim(username) WHERE username <> btrim(username);

CREATE UNIQUE INDEX uq_users_email_lower ON users (lower(email));
CREATE UNIQUE INDEX uq_users_username_lower ON users (lower(username));
