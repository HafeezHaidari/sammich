-- Any AI app can connect, so the kind of its token is no longer named after one of them.
-- Existing tokens keep working. Revoked and expired ones are renamed too, because the constraint covers every row.

ALTER TABLE access_token DROP CONSTRAINT access_token_kind_valid;

UPDATE access_token SET kind = 'ASSISTANT' WHERE kind = 'CLAUDE';

ALTER TABLE access_token
    ADD CONSTRAINT access_token_kind_valid CHECK (kind IN ('ASSISTANT', 'SHORTCUT', 'WIDGET', 'SESSION'));
