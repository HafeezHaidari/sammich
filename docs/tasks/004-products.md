# Task 004: Products, errors and log hygiene

You are a worker on Sammich, a self-hosted nutrition tracker. The schema, Docker Compose and CI exist. There is no application code yet, so this task also sets the patterns that later tasks follow.

## 1. Goal and context

Products can be created, replaced, read and searched through REST. All rules live in a service that the MCP tools will reuse in milestone 3. Errors have one format, and no error can put product data into a log.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Data model" (`product`), "Calculation rules" with "Label input", "Shared JSON" (product), "REST API" with "Products" and "Errors", "Security" (logs)
3. `docs/DECISIONS.md`: "Database" and "Domain"
4. `backend/src/main/resources/db/migration/V1__create_schema.sql`

## 2. Scope

You may create or change only:

- `backend/src/main/java/**` and `backend/src/test/java/**`
- `backend/src/main/resources/application.yaml`
- `compose.yaml`, only the `db` command for log verbosity
- `docs/reports/004-products.md`

Build the following.

**Structure**
- Packages by feature: `sammich.product` for products, `sammich.common` for the clock and error handling.
- Controllers map JSON and call the service. The service has no web types, so MCP tools can call it unchanged. It returns the product with its warnings, and reports a duplicate together with the existing products.
- A `Clock` bean supplies every timestamp.

**Endpoints**, as described in the architecture document
- `POST /api/v1/products`, `PUT /api/v1/products/{id}`, `GET /api/v1/products/{id}`, `GET /api/v1/products?query=&limit=`

**Input handling**
- Numbers have at most 10 digits before and 10 after the decimal point. Check this before any arithmetic, because a value like `1e1000000000` can otherwise exhaust memory.
- Check limits after converting to per 100 and rounding. A serving size that rounds to 0 is invalid.
- Unknown JSON fields are rejected, so a typo such as `fiber` is not silently lost.
- All field errors of a request are reported together.

**Duplicates**
- The unique index decides. Two simultaneous requests for the same product store one row, and the other gets `DUPLICATE_PRODUCT` with the existing product, never a 500.

**Search**
- As described under "Products" in the architecture document. `%`, `_` and `\` in the query are ordinary characters.
- The threshold applies only to this query and must not leak into other uses of the pooled connection.
- `lastLoggedAt` and `lastAmount` come from the newest entry of each product. There are no meal services yet, so tests insert entries with SQL.

**Errors**
- One handler produces `application/problem+json` with `code` for every error, including unknown paths, unsupported methods, malformed JSON and unexpected exceptions.
- Messages may name fields and limits. They never contain SQL, class names or stack traces.

**Log hygiene**
- JDBC driver property `logServerErrorDetail=false`, set so that it applies in development, tests and Compose.
- PostgreSQL in Compose runs with `log_error_verbosity=terse`.
- Validation errors, malformed JSON and constraint errors must not log names or values.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. JSON field names, status codes and error codes are binding.
- `CLAUDE.md`, all rules. Never use `double` or `float`, also not when JSON is read.

## 4. Non-goals

- No meals, entries, days, targets or `SAMMICH_TIMEZONE`
- No authentication or MCP
- No deleting or archiving of products, no paging beyond `limit`
- No new dependencies or migrations, and no changes to existing tests

## 5. Acceptance criteria

1. `./mvnw verify` passes. The existing 136 tests are unchanged.
2. REST tests against PostgreSQL cover create, replace, read and search, with the exact JSON from the architecture document, including null fields and numbers without trailing zeros.
3. Per-serving labels work: 30 g with 114 kcal, sent with `valuesPer` 30, is stored as 380 kcal per 100.
4. Unit tests cover every limit in "Label input" on both sides of the boundary, for `G` and `ML`.
5. These label cases give exactly this result, with values per 100 g:

   | Case | kcal | protein | carbs | fat | fibre | polyols | Warning |
   |---|---|---|---|---|---|---|---|
   | Skyr | 63 | 11 | 4 | 0.2 | – | – | none |
   | Skyr, kJ entered as kcal | 264 | 11 | 4 | 0.2 | – | – | `POSSIBLE_KJ_VALUE` |
   | Skyr, typing error | 630 | 11 | 4 | 0.2 | – | – | `ENERGY_MISMATCH` |
   | Oats | 372 | 13.5 | 58.7 | 7 | 10 | – | none |
   | Erythritol | 0 | 0 | 100 | 0 | – | 100 | none |
   | Xylitol | 240 | 0 | 100 | 0 | – | 100 | none |
   | Beer | 42 | 0.5 | 3.1 | 0 | – | – | `ENERGY_MISMATCH` |

6. These searches find the product, and `tomato` finds none of them:

   | Query | Product |
   |---|---|
   | `Skir Natur` | Skyr Natur (Example Dairy) |
   | `Quark` | Magerquark (Example Dairy) |
   | `Ei` | Hühnerei |
   | `hafer flocken` | Haferflocken zart (Example Mill) |
   | `Joghurt` | Jogurt Natur |

7. Tests show the order of search results with and without a query, the limits 1 and 20, and that `%` finds only names containing a percent sign.
8. Tests cover each error code this task can produce, with status and content type. This includes an unknown field, malformed JSON, an invalid UUID, `1e1000000000`, an unknown path and an unsupported method.
9. A test sends two simultaneous requests for the same new product. One gets 201, the other 409 with the existing product, and one row exists.
10. A test sends requests with recognisable made-up names and values that fail in every possible way, including a constraint error reached by bypassing the service validation. None of these names or values appears in the captured log output.
11. In Compose, a duplicate product and a direct SQL constraint error leave no product name in `docker compose logs`, for both services.
12. `grep -rnE '\b(double|float|Double|Float)\b' backend/src` finds nothing.

## 6. Branch and commands

Work in the main checkout on branch `task/004-products`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Generate the password for your local `.env` yourself and never print it. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/004-products.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **Patterns:** in at most ten lines, how later features should build their services, controllers, errors and tests
3. **Test output:** the final lines of `./mvnw verify`
4. **Example:** one request and response each for create with a warning, duplicate, search and validation error
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Deviations**
7. **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `004 done` or `004 blocked: <reason>`.
