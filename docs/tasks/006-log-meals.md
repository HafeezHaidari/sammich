# Task 006: Log meals

You are a worker on Sammich, a self-hosted nutrition tracker. Products, targets and day summaries exist. This task adds the central function: logging a meal.

## 1. Goal and context

`POST /api/v1/meals` stores one or more items, products or estimates, and returns the updated day. Retries never create duplicates. The service will also serve the MCP tool `log_meal` in milestone 3, where the key is optional.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Data model" (`meal_log`, `meal_entry`), "Calculation rules", "Shared JSON" (entry, log request, log response), "REST API", "Errors"
3. `docs/DECISIONS.md`: "Domain" and "Logging meals"
4. `docs/reports/004-products.md`, section "Patterns", and `docs/reports/005-targets-and-days.md`, section "For task 006"
5. The existing code in `backend/src/main/java/sammich/` and its tests

## 2. Scope

You may create or change only:

- `backend/src/main/java/**` and `backend/src/test/java/**`
- `docs/reports/006-log-meals.md`

Build the following.

**Service and endpoint**
- `POST /api/v1/meals`, 201 for a new meal and 200 for a replay. REST requires `idempotencyKey`; the service accepts a call without one.
- One transaction per call. If any item is invalid, nothing is stored.
- Products are read through the product service. Their values, name and brand are copied into the entry.
- The day of an entry comes from `DayCalendar`. Add reading of times without offset there, so that no other class uses a zone.

**Input**
- Extend `JsonFields` for nested objects and arrays. All errors are reported together, with paths such as `items[0].amount`, and unknown fields are rejected on every level.
- The digit limit is checked before any arithmetic, as in the other services.

**Idempotency**
- Check the input first, then the key, then whether the products exist. A replay therefore still works if a product has changed since.
- The unique constraint on the key decides between simultaneous calls. The second one waits for the first and returns its result. If the first one fails, the second one stores the meal.
- The hash is calculated from an unambiguous form of the request, following "Log response" in the architecture document. Different requests must never have the same form, whatever characters a description contains.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. JSON field names, limits, rounding and error codes are binding.
- `CLAUDE.md`, all rules

## 4. Non-goals

- No editing or deleting of entries. Tests delete with SQL.
- No authentication or MCP. `access_token_id` stays null.
- No meal templates and no favourites
- No new dependencies or migrations, and no changes to existing tests. Adding helpers to `RestTests` is allowed.

## 5. Acceptance criteria

1. `./mvnw verify` passes. The existing 375 tests are unchanged.
2. A test logs the documented example, 250 g of Skyr and an estimate, and compares the exact JSON of the response and of `GET /days/{date}`. It also checks the stored totals (157.50 kcal, 27.50 g protein, 10.00 g carbs, 0.50 g fat for the Skyr) and the snapshot.
3. Tests cover `SERVING`, including half a serving, a drink in ml, and a product without a serving size.
4. A test changes a product after logging. The entry, the day and a replay stay the same, and a new meal uses the new values.
5. Tests cover each limit in "Log request" on both sides, including 30 and 31 items, 10,000 and 10,000.01 g, an amount that rounds to 0, and a serving amount that exceeds the limit only after conversion.
6. Tests show that one invalid item stores nothing, that several errors in several items are reported together with their paths, and that an unknown field inside an item and inside an estimate is rejected.
7. Tests cover `eatenAt`: missing, with offset, without offset in summer and winter, in the skipped and in the repeated hour of the clock changes in 2026, exactly 24 hours ahead and one second more, before 2000, and a time just before and after midnight in Berlin.
8. Tests cover replays: same key and content, numbers written differently (`250` and `250.0`), different content, different item order, `eatenAt` added, entries deleted since, and a deleted entry that is not recreated.
9. A test sends two simultaneous requests with the same key and content, 20 times. One gets 201, the other 200, both name the same meal, and it is stored once. A second test does this with different content: one gets 201 and the other 409.
10. A test shows that a simultaneous second call stores the meal if the first one fails after inserting its key.
11. Tests cover `possibleDuplicateOf`: just under and just over 10 minutes, no flag on a replay, no flag if all entries of the earlier meal were deleted, and the newest of several matches.
12. A test shows that items keep their order in the response and in `GET /days/{date}`.
13. A test shows that two requests whose descriptions are chosen to imitate each other's structure get different hashes.
14. The log hygiene test for the new endpoint shows that no description, product name, amount or key appears in the log after failures of every kind.
15. `grep -rnE '\b(double|float|Double|Float)\b' backend/src` finds nothing.

## 6. Branch and commands

Work in the main checkout on branch `task/006-log-meals`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Log one invented meal against the Compose stack and check the summary. Generate the password for your local `.env` yourself and never print it. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/006-log-meals.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **For task 007:** in at most ten lines, what editing and deleting entries should reuse
3. **Test output:** the final lines of `./mvnw verify`
4. **Example:** one request and response each for a new meal, a replay, a conflict and a validation error
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Deviations**
7. **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `006 done` or `006 blocked: <reason>`.
