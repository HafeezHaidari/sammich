-- Lets apps connect with OAuth, see "Connecting AI apps" in docs/ARCHITECTURE.md.
-- Rows are removed when the next app registers or asks, so no separate job is needed.

CREATE TABLE oauth_app (
    id            uuid        NOT NULL,
    name          text,
    -- Null for apps that cannot keep a secret.
    secret_hash   text,
    redirect_uris text[]      NOT NULL,
    created_at    timestamptz NOT NULL,
    -- When the app got its first token. Until then, it is removed after a day.
    connected_at  timestamptz,
    CONSTRAINT oauth_app_pk PRIMARY KEY (id),
    CONSTRAINT oauth_app_name_length CHECK (char_length(name) BETWEEN 1 AND 100),
    CONSTRAINT oauth_app_secret_hash_format CHECK (secret_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT oauth_app_redirect_uris_count CHECK (cardinality(redirect_uris) BETWEEN 1 AND 10)
);

-- Waits for the decision of the owner, and is deleted with it.
CREATE TABLE oauth_request (
    id             uuid        NOT NULL,
    app_id         uuid        NOT NULL,
    redirect_uri   text        NOT NULL,
    state          text,
    code_challenge text        NOT NULL,
    resource       text        NOT NULL,
    created_at     timestamptz NOT NULL,
    expires_at     timestamptz NOT NULL,
    CONSTRAINT oauth_request_pk PRIMARY KEY (id),
    CONSTRAINT oauth_request_app_fk FOREIGN KEY (app_id) REFERENCES oauth_app (id) ON DELETE CASCADE
);

CREATE INDEX oauth_request_app_id_idx ON oauth_request (app_id);

CREATE TABLE oauth_code (
    code_hash       text        NOT NULL,
    app_id          uuid        NOT NULL,
    redirect_uri    text        NOT NULL,
    code_challenge  text        NOT NULL,
    resource        text        NOT NULL,
    expires_at      timestamptz NOT NULL,
    -- The token this code gave. A used code is kept as long as the token is valid, because a second use revokes it.
    access_token_id uuid,
    CONSTRAINT oauth_code_pk PRIMARY KEY (code_hash),
    CONSTRAINT oauth_code_code_hash_format CHECK (code_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT oauth_code_app_fk FOREIGN KEY (app_id) REFERENCES oauth_app (id) ON DELETE CASCADE
);
