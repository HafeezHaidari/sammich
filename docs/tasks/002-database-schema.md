# Task 002: Database schema

You are a worker on Sammich, a self-hosted nutrition tracker. The backend starts, connects to PostgreSQL 18 and runs Flyway, but has no migrations yet.

## 1. Goal and context

Create the complete v1 schema as the first Flyway migration, and prove with tests that the database itself enforces the rules. Services and entities follow in milestone 2.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`, section "Data model". It is the contract for tables, columns, types and rules.
3. `docs/DECISIONS.md`, section "Domain"
4. `backend/src/test/java/sammich/`, for the existing test setup

## 2. Scope

You may create or change only:

- `backend/src/main/resources/db/migration/V1__create_schema.sql`
- `backend/src/test/java/sammich/**`
- `docs/reports/002-database-schema.md`

Build the following.

**Migration**
- Tables `access_token`, `product`, `meal_log`, `meal_entry` and `targets`, with exactly the columns and types in the architecture document.
- Every column is `NOT NULL` unless the document marks it as null.
- Every rule in the document is a constraint. Give each constraint and index an explicit, readable name, such as `product_serving_size_positive`. Later tasks map these names to error codes.
- No defaults for IDs or timestamps. The application sets them, so tests can control time.
- Foreign keys do not cascade. Deleting a referenced row must fail.

**Rules that need care**
- Names, labels and descriptions must contain more than whitespace.
- `polyols` must not exceed `carbs`. The other plausibility limits belong to the service layer, not to the database.
- Hashes are 64 lower-case hexadecimal characters.
- `meal_entry` is either complete with a product (`estimated` false; product, basis, amount and all four per-100 values set) or an estimate (`estimated` true; all of those null). No mixture.
- Product uniqueness ignores case, and a missing brand equals an empty one.

**Indexes**
- Trigram search: extension `pg_trgm` and one GIN index on `lower(name || ' ' || coalesce(brand, ''))`.
- `meal_entry (local_date)`, `meal_entry (meal_log_id)`, `meal_entry (product_id, eaten_at)`
- `meal_log (request_hash, created_at)`

**Tests**
- Use the existing Testcontainers setup and `JdbcTemplate`. Each test leaves no data behind.
- Cover every constraint with a rejected case that checks the constraint name, plus at least one accepted case per table.
- Keep the tests readable, for example with small helper methods that insert a valid row and let a test change one value.

## 3. Contracts

- `docs/ARCHITECTURE.md`, section "Data model"
- `CLAUDE.md`, sections "Database" and "Security"

If the architecture document leaves a detail open, choose the stricter option and record it as a deviation.

## 4. Non-goals

- No JPA entities, repositories, services or controllers
- No seed data
- No triggers, stored procedures, views or PostgreSQL enum types
- No tables for later features such as weight or barcodes
- No new dependencies, and no changes to `application.yaml`, `compose.yaml` or `docs/` except your report

## 5. Acceptance criteria

1. `./mvnw verify` passes in `backend/` with no environment variables set. The existing seven tests are unchanged and pass.
2. The migration runs on an empty PostgreSQL 18 database, and the "No migrations found" warning is gone.
3. A test compares the actual columns, types, precision and nullability of all five tables with the architecture document.
4. For every named check, unique and foreign key constraint, a test shows a rejected row and checks the constraint name.
5. Tests show that these are accepted: a product with only required values, an entry with a product, an estimate, a log call without idempotency key, two log calls without a key, and targets with only one value set.
6. Tests show that these are rejected: the same product name in different case, the same name once with a null brand and once with an empty one, a reused idempotency key, an estimate with an amount, and a product entry without a snapshot.
7. A test shows that a product used by an entry cannot be deleted, and that deleting an entry keeps its `meal_log` row.
8. A test shows that a misspelled product name is found through trigram similarity on the indexed expression.
9. The Compose stack becomes healthy with a new volume, and again after `docker compose down` and `up`.

## 6. Branch and commands

Work in the main checkout on branch `task/002-database-schema`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

```bash
docker compose exec db psql -U sammich -d sammich -c '\d meal_entry'
```

Generate the password for your local `.env` yourself and never print it. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/002-database-schema.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **Test output:** the final lines of `./mvnw verify` and the output of `\d meal_entry`
3. **Constraint list:** each constraint name with the test that covers it
4. **Acceptance criteria:** each number with pass or fail and how you checked it
5. **Deviations**
6. **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `002 done` or `002 blocked: <reason>`.
