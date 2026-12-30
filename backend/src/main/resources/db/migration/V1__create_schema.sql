-- The rules are described in docs/ARCHITECTURE.md, section "Data model".
-- The application maps constraint names to error codes, so treat them as part of the contract.
-- IDs and timestamps have no defaults: the application sets them.
-- numeric accepts NaN and sorts it above every number, so ">= 0" alone would let it through.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE access_token (
    id           uuid        NOT NULL,
    kind         text        NOT NULL,
    label        text        NOT NULL,
    token_hash   text        NOT NULL,
    created_at   timestamptz NOT NULL,
    last_used_at timestamptz,
    expires_at   timestamptz,
    revoked_at   timestamptz,
    CONSTRAINT access_token_pk PRIMARY KEY (id),
    CONSTRAINT access_token_kind_valid CHECK (kind IN ('CLAUDE', 'SHORTCUT', 'WIDGET', 'SESSION')),
    CONSTRAINT access_token_label_length CHECK (char_length(label) BETWEEN 1 AND 100),
    CONSTRAINT access_token_label_not_blank CHECK (label ~ '[^[:space:]]'),
    CONSTRAINT access_token_token_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT access_token_token_hash_unique UNIQUE (token_hash)
);

CREATE TABLE product (
    id           uuid          NOT NULL,
    name         text          NOT NULL,
    brand        text,
    basis        text          NOT NULL,
    kcal         numeric(7, 2) NOT NULL,
    protein      numeric(7, 2) NOT NULL,
    carbs        numeric(7, 2) NOT NULL,
    fat          numeric(7, 2) NOT NULL,
    fibre        numeric(7, 2),
    polyols      numeric(7, 2),
    serving_size numeric(8, 2),
    created_at   timestamptz   NOT NULL,
    updated_at   timestamptz   NOT NULL,
    CONSTRAINT product_pk PRIMARY KEY (id),
    CONSTRAINT product_name_length CHECK (char_length(name) BETWEEN 1 AND 200),
    CONSTRAINT product_name_not_blank CHECK (name ~ '[^[:space:]]'),
    CONSTRAINT product_brand_length CHECK (char_length(brand) <= 200),
    -- An empty brand is allowed and equals a missing one.
    CONSTRAINT product_brand_not_whitespace CHECK (brand = '' OR brand ~ '[^[:space:]]'),
    CONSTRAINT product_basis_valid CHECK (basis IN ('G', 'ML')),
    CONSTRAINT product_kcal_not_negative CHECK (kcal >= 0 AND kcal <> 'NaN'),
    CONSTRAINT product_protein_not_negative CHECK (protein >= 0 AND protein <> 'NaN'),
    CONSTRAINT product_carbs_not_negative CHECK (carbs >= 0 AND carbs <> 'NaN'),
    CONSTRAINT product_fat_not_negative CHECK (fat >= 0 AND fat <> 'NaN'),
    CONSTRAINT product_fibre_not_negative CHECK (fibre >= 0 AND fibre <> 'NaN'),
    CONSTRAINT product_polyols_not_negative CHECK (polyols >= 0 AND polyols <> 'NaN'),
    CONSTRAINT product_polyols_within_carbs CHECK (polyols <= carbs),
    CONSTRAINT product_serving_size_positive CHECK (serving_size > 0 AND serving_size <> 'NaN')
);

CREATE UNIQUE INDEX product_name_brand_unique ON product (lower(name), lower(coalesce(brand, '')));

-- Search queries must use exactly this expression.
CREATE INDEX product_search_idx ON product USING gin (lower(name || ' ' || coalesce(brand, '')) gin_trgm_ops);

CREATE TABLE meal_log (
    id              uuid        NOT NULL,
    idempotency_key text,
    request_hash    text        NOT NULL,
    access_token_id uuid,
    created_at      timestamptz NOT NULL,
    CONSTRAINT meal_log_pk PRIMARY KEY (id),
    CONSTRAINT meal_log_idempotency_key_length CHECK (char_length(idempotency_key) BETWEEN 8 AND 100),
    CONSTRAINT meal_log_idempotency_key_unique UNIQUE (idempotency_key),
    CONSTRAINT meal_log_request_hash_format CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT meal_log_access_token_fk FOREIGN KEY (access_token_id) REFERENCES access_token (id)
);

CREATE INDEX meal_log_request_hash_created_at_idx ON meal_log (request_hash, created_at);

CREATE TABLE meal_entry (
    id              uuid          NOT NULL,
    meal_log_id     uuid          NOT NULL,
    product_id      uuid,
    name            text          NOT NULL,
    estimated       boolean       NOT NULL,
    basis           text,
    amount          numeric(8, 2),
    kcal_per_100    numeric(7, 2),
    protein_per_100 numeric(7, 2),
    carbs_per_100   numeric(7, 2),
    fat_per_100     numeric(7, 2),
    kcal            numeric(9, 2) NOT NULL,
    protein         numeric(9, 2) NOT NULL,
    carbs           numeric(9, 2) NOT NULL,
    fat             numeric(9, 2) NOT NULL,
    eaten_at        timestamptz   NOT NULL,
    local_date      date          NOT NULL,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    CONSTRAINT meal_entry_pk PRIMARY KEY (id),
    CONSTRAINT meal_entry_meal_log_fk FOREIGN KEY (meal_log_id) REFERENCES meal_log (id),
    CONSTRAINT meal_entry_product_fk FOREIGN KEY (product_id) REFERENCES product (id),
    CONSTRAINT meal_entry_name_length CHECK (char_length(name) BETWEEN 1 AND 410),
    CONSTRAINT meal_entry_name_not_blank CHECK (name ~ '[^[:space:]]'),
    -- Either all seven product values are set, or the entry is an estimate and none of them is.
    CONSTRAINT meal_entry_product_or_estimate CHECK (
        num_nulls(product_id, basis, amount, kcal_per_100, protein_per_100, carbs_per_100, fat_per_100)
            = CASE WHEN estimated THEN 7 ELSE 0 END
    ),
    CONSTRAINT meal_entry_basis_valid CHECK (basis IN ('G', 'ML')),
    CONSTRAINT meal_entry_amount_positive CHECK (amount > 0 AND amount <> 'NaN'),
    CONSTRAINT meal_entry_kcal_per_100_not_negative CHECK (kcal_per_100 >= 0 AND kcal_per_100 <> 'NaN'),
    CONSTRAINT meal_entry_protein_per_100_not_negative CHECK (protein_per_100 >= 0 AND protein_per_100 <> 'NaN'),
    CONSTRAINT meal_entry_carbs_per_100_not_negative CHECK (carbs_per_100 >= 0 AND carbs_per_100 <> 'NaN'),
    CONSTRAINT meal_entry_fat_per_100_not_negative CHECK (fat_per_100 >= 0 AND fat_per_100 <> 'NaN'),
    CONSTRAINT meal_entry_kcal_not_negative CHECK (kcal >= 0 AND kcal <> 'NaN'),
    CONSTRAINT meal_entry_protein_not_negative CHECK (protein >= 0 AND protein <> 'NaN'),
    CONSTRAINT meal_entry_carbs_not_negative CHECK (carbs >= 0 AND carbs <> 'NaN'),
    CONSTRAINT meal_entry_fat_not_negative CHECK (fat >= 0 AND fat <> 'NaN')
);

CREATE INDEX meal_entry_local_date_idx ON meal_entry (local_date);
CREATE INDEX meal_entry_meal_log_id_idx ON meal_entry (meal_log_id);
CREATE INDEX meal_entry_product_id_eaten_at_idx ON meal_entry (product_id, eaten_at);

CREATE TABLE targets (
    effective_from date NOT NULL,
    kcal           numeric(7, 1),
    protein        numeric(7, 1),
    carbs          numeric(7, 1),
    fat            numeric(7, 1),
    CONSTRAINT targets_pk PRIMARY KEY (effective_from),
    CONSTRAINT targets_kcal_positive CHECK (kcal > 0 AND kcal <> 'NaN'),
    CONSTRAINT targets_protein_positive CHECK (protein > 0 AND protein <> 'NaN'),
    CONSTRAINT targets_carbs_positive CHECK (carbs > 0 AND carbs <> 'NaN'),
    CONSTRAINT targets_fat_positive CHECK (fat > 0 AND fat <> 'NaN')
);
