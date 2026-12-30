# Report 002: Database schema

Result: done. All nine acceptance criteria pass.

## Changes

| File | Content |
|---|---|
| `backend/src/main/resources/db/migration/V1__create_schema.sql` | extension `pg_trgm`, five tables, 47 named constraints (one is a unique index), five further indexes |
| `backend/src/test/java/sammich/DatabaseSchemaTests.java` | compares tables, columns, types, nullability, defaults and indexes with the architecture document |
| `backend/src/test/java/sammich/DatabaseConstraintTests.java` | accepted and rejected rows, foreign keys, trigram search |
| `docs/reports/002-database-schema.md` | this report |

## Test output

`./mvnw verify`, with no `SAMMICH_*` variable set:

```text
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseSchemaTests
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabasePasswordCheckTests
[INFO] Tests run: 117, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseConstraintTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.SammichApplicationTests
[INFO] Tests run: 136, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  15.284 s
```

`docker compose exec db psql -U sammich -d sammich -c '\d meal_entry'`:

```text
                          Table "public.meal_entry"
     Column      |           Type           | Collation | Nullable | Default
-----------------+--------------------------+-----------+----------+---------
 id              | uuid                     |           | not null |
 meal_log_id     | uuid                     |           | not null |
 product_id      | uuid                     |           |          |
 name            | text                     |           | not null |
 estimated       | boolean                  |           | not null |
 basis           | text                     |           |          |
 amount          | numeric(8,2)             |           |          |
 kcal_per_100    | numeric(7,2)             |           |          |
 protein_per_100 | numeric(7,2)             |           |          |
 carbs_per_100   | numeric(7,2)             |           |          |
 fat_per_100     | numeric(7,2)             |           |          |
 kcal            | numeric(9,2)             |           | not null |
 protein         | numeric(9,2)             |           | not null |
 carbs           | numeric(9,2)             |           | not null |
 fat             | numeric(9,2)             |           | not null |
 eaten_at        | timestamp with time zone |           | not null |
 local_date      | date                     |           | not null |
 created_at      | timestamp with time zone |           | not null |
 updated_at      | timestamp with time zone |           | not null |
Indexes:
    "meal_entry_pk" PRIMARY KEY, btree (id)
    "meal_entry_local_date_idx" btree (local_date)
    "meal_entry_meal_log_id_idx" btree (meal_log_id)
    "meal_entry_product_id_eaten_at_idx" btree (product_id, eaten_at)
Check constraints:
    "meal_entry_amount_positive" CHECK (amount > 0::numeric AND amount <> 'NaN'::numeric)
    "meal_entry_basis_valid" CHECK (basis = ANY (ARRAY['G'::text, 'ML'::text]))
    "meal_entry_carbs_not_negative" CHECK (carbs >= 0::numeric AND carbs <> 'NaN'::numeric)
    "meal_entry_carbs_per_100_not_negative" CHECK (carbs_per_100 >= 0::numeric AND carbs_per_100 <> 'NaN'::numeric)
    "meal_entry_fat_not_negative" CHECK (fat >= 0::numeric AND fat <> 'NaN'::numeric)
    "meal_entry_fat_per_100_not_negative" CHECK (fat_per_100 >= 0::numeric AND fat_per_100 <> 'NaN'::numeric)
    "meal_entry_kcal_not_negative" CHECK (kcal >= 0::numeric AND kcal <> 'NaN'::numeric)
    "meal_entry_kcal_per_100_not_negative" CHECK (kcal_per_100 >= 0::numeric AND kcal_per_100 <> 'NaN'::numeric)
    "meal_entry_name_length" CHECK (char_length(name) >= 1 AND char_length(name) <= 410)
    "meal_entry_name_not_blank" CHECK (name ~ '[^[:space:]]'::text)
    "meal_entry_product_or_estimate" CHECK (num_nulls(product_id, basis, amount, kcal_per_100, protein_per_100, carbs_per_100, fat_per_100) =
CASE
    WHEN estimated THEN 7
    ELSE 0
END)
    "meal_entry_protein_not_negative" CHECK (protein >= 0::numeric AND protein <> 'NaN'::numeric)
    "meal_entry_protein_per_100_not_negative" CHECK (protein_per_100 >= 0::numeric AND protein_per_100 <> 'NaN'::numeric)
Foreign-key constraints:
    "meal_entry_meal_log_fk" FOREIGN KEY (meal_log_id) REFERENCES meal_log(id)
    "meal_entry_product_fk" FOREIGN KEY (product_id) REFERENCES product(id)
```

## Constraint list

All tests are in `DatabaseConstraintTests` and check the constraint name reported by PostgreSQL.

| Constraint | Test |
|---|---|
| `access_token_pk` | `rejectsReusedPrimaryKey` |
| `access_token_kind_valid` | `rejectsInvalidValue` |
| `access_token_label_length` | `rejectsInvalidValue` |
| `access_token_label_not_blank` | `rejectsInvalidValue` |
| `access_token_token_hash_format` | `rejectsInvalidValue` |
| `access_token_token_hash_unique` | `rejectsReusedTokenHash` |
| `product_pk` | `rejectsReusedPrimaryKey` |
| `product_name_length` | `rejectsInvalidValue` |
| `product_name_not_blank` | `rejectsInvalidValue` |
| `product_brand_length` | `rejectsInvalidValue` |
| `product_brand_not_whitespace` | `rejectsInvalidValue` |
| `product_basis_valid` | `rejectsInvalidValue` |
| `product_kcal_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `product_protein_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `product_carbs_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `product_fat_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `product_fibre_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `product_polyols_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `product_polyols_within_carbs` | `rejectsInvalidValue` |
| `product_serving_size_positive` | `rejectsInvalidValue`, `rejectsNaN` |
| `product_name_brand_unique` | `rejectsProductNameInDifferentCase`, `rejectsSameProductWithMissingAndEmptyBrand` |
| `meal_log_pk` | `rejectsReusedPrimaryKey` |
| `meal_log_idempotency_key_length` | `rejectsInvalidValue` |
| `meal_log_idempotency_key_unique` | `rejectsReusedIdempotencyKey` |
| `meal_log_request_hash_format` | `rejectsInvalidValue` |
| `meal_log_access_token_fk` | `rejectsMealLogWithUnknownToken`, `rejectsDeletingUsedToken` |
| `meal_entry_pk` | `rejectsReusedPrimaryKey` |
| `meal_entry_meal_log_fk` | `rejectsEntryWithUnknownMealLog`, `rejectsDeletingMealLogWithEntries` |
| `meal_entry_product_fk` | `rejectsEntryWithUnknownProduct`, `rejectsDeletingUsedProduct` |
| `meal_entry_name_length` | `rejectsInvalidValue` |
| `meal_entry_name_not_blank` | `rejectsInvalidValue` |
| `meal_entry_product_or_estimate` | `rejectsMixtureOfProductEntryAndEstimate`, `rejectsIncompleteProductEntry`, `rejectsProductEntryWithoutSnapshot`, `rejectsProductEntryMarkedAsEstimate`, `rejectsEstimateNotMarkedAsEstimate` |
| `meal_entry_basis_valid` | `rejectsInvalidValue` |
| `meal_entry_amount_positive` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_kcal_per_100_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_protein_per_100_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_carbs_per_100_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_fat_per_100_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_kcal_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_protein_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_carbs_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `meal_entry_fat_not_negative` | `rejectsInvalidValue`, `rejectsNaN` |
| `targets_pk` | `rejectsReusedPrimaryKey` |
| `targets_kcal_positive` | `rejectsInvalidValue`, `rejectsNaN` |
| `targets_protein_positive` | `rejectsInvalidValue`, `rejectsNaN` |
| `targets_carbs_positive` | `rejectsInvalidValue`, `rejectsNaN` |
| `targets_fat_positive` | `rejectsInvalidValue`, `rejectsNaN` |

`NOT NULL` is checked through the catalog in `DatabaseSchemaTests`, not with rejected rows.

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`, output above. The existing test files are unchanged. |
| 2 | pass | Flyway applied version 1 to an empty PostgreSQL 18.7 in Compose. "No migrations found" appears neither in the test output nor in the app log. |
| 3 | pass | `accessTokenColumns`, `productColumns`, `mealLogColumns`, `mealEntryColumns`, `targetsColumns` |
| 4 | pass | list above. A script confirmed that each name in the migration appears in the tests. |
| 5 | pass | `acceptsProductWithOnlyRequiredValues`, `acceptsEntryWithProduct`, `acceptsEstimate`, `acceptsSeveralMealLogsWithoutIdempotencyKeyOrToken` (covers one and two calls), `acceptsTargetsWithOnlyOneValue` |
| 6 | pass | `rejectsProductNameInDifferentCase`, `rejectsSameProductWithMissingAndEmptyBrand`, `rejectsReusedIdempotencyKey`, `rejectsMixtureOfProductEntryAndEstimate`, `rejectsProductEntryWithoutSnapshot` |
| 7 | pass | `rejectsDeletingUsedProduct`, `deletingEntryKeepsMealLog` |
| 8 | pass | `findsMisspelledNameThroughTrigramIndex`, `findsMisspelledNameOfBrandedProductThroughTrigramIndex`. Both also check with `EXPLAIN` that the index can serve the query, with sequential scans disabled because the tables are tiny. |
| 9 | pass | `docker compose up --build -d --wait` with a new volume, `down`, `up -d --wait`: both services healthy each time. A row written before `down` was still there. |

After each test in `DatabaseConstraintTests`, a check confirms that all five tables are empty.

## Deviations

Stricter than the architecture document, where it leaves a detail open:

- **`NaN` is rejected** in every numeric column. PostgreSQL's `numeric` accepts it and sorts it above all numbers, so `>= 0` alone would let it through and one row would spoil every sum.
- **A brand of only whitespace is rejected** (`product_brand_not_whitespace`). It would otherwise bypass the rule that a missing brand equals an empty one. An empty brand stays allowed.
- **The per-100 snapshot in `meal_entry` must be ≥ 0**, and its `basis` must be `G` or `ML`, as in `product`.

Other choices:

- **`product_name_brand_unique` is a unique index**, because PostgreSQL has no unique constraints on expressions. Violations report its name like a constraint.
- **`NOT NULL` constraints have PostgreSQL's generated names**, such as `product_name_not_null`. PostgreSQL 18 lists them as constraints; naming each one by hand would only repeat the same pattern.
- **Targets with all four values null are accepted.** The document does not forbid it, and `PUT /targets` may need such a row to remove all targets from today on.

## Open problems

For milestone 2:

- **Constraint errors contain row data.** PostgreSQL adds "Failing row contains (...)" or the duplicate key to the error, and by default writes it to its own log too. Product names and meal values could therefore reach the logs, which `CLAUDE.md` forbids. Validate before writing, and keep these messages out of the app and database logs. pgjdbc has `logServerErrorDetail=false`; I have not tested it.
- **The `%` operator misses branded products.** It compares the query with name and brand together, so a brand lowers the score. Word similarity (`<%`) does not have this problem and uses the same index. Measured, with default thresholds 0.3 for `%` and 0.6 for `<%`:

  | Query | Product | `similarity` | `word_similarity` |
  |---|---|---|---|
  | `skir natur` | `skyr natur example dairy` | 0.29 | 0.57 |
  | `skyr natr` | `skyr natur example dairy` | 0.30 (0.296) | 0.80 |

  "Skir Natur" is missed by both defaults, so the search task should choose a lower `pg_trgm.word_similarity_threshold`.
- **Surrounding whitespace is not normalised.** `Skyr` and `Skyr ` are different products for the database. The service layer should trim names and brands.
- **Non-breaking spaces do not count as whitespace** in the not-blank checks. Java's `isBlank()` treats them the same way.

Cleanup: the stack, its volume and the generated `.env` were removed. The image `sammich-app` remains in the local Docker cache.
