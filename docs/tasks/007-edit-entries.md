# Task 007: Edit and delete entries

You are a worker on Sammich, a self-hosted nutrition tracker. Meals can be logged and read. This task completes milestone 2.

## 1. Goal and context

An entry can be corrected or deleted, and the response shows the updated day. The service will also serve the MCP tools `update_entry` and `delete_entry` in milestone 3. In addition, fractions of servings are no longer rounded before the conversion.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Calculation rules", "Shared JSON" (entry, log request), "REST API" with "Entries", "Errors"
3. `docs/DECISIONS.md`: "Domain" and "Logging meals"
4. `docs/reports/004-products.md`, section "Patterns", and `docs/reports/006-log-meals.md`, section "For task 007"
5. The existing code in `backend/src/main/java/sammich/meal/` and its tests

## 2. Scope

You may create or change only:

- `backend/src/main/java/**` and `backend/src/test/java/**`
- `docs/reports/007-edit-entries.md`

Build the following.

**Editing:** `PATCH /api/v1/entries/{id}`
- As described under "Entries" in the architecture document.
- A new amount recalculates the totals from the entry's own snapshot. The product is read only to convert servings into g or ml.
- A new `eatenAt` also sets `local_date`. Other changes leave `local_date` alone, even if the configured timezone has changed since.
- `updated_at` changes, `created_at` never does.
- Simultaneous edits of the same entry do not lose changes: if one changes the amount and the other the time, both are kept.

**Deleting:** `DELETE /api/v1/entries/{id}`
- Deletes the row and returns the deleted entry with the summary of its day. The `meal_log` row stays.

**Fractions of servings**
- For `SERVING`, only the resulting amount in g or ml is rounded and limited, not the number of servings. This applies to logging and editing.

Checks and calculations that logging already has are reused, not copied.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. JSON field names, limits, rounding and error codes are binding.
- `CLAUDE.md`, all rules

## 4. Non-goals

- No editing of a product entry's name or macros, and no change from an estimate to a product or back
- No undo, no soft delete, no bulk operations
- No authentication or MCP
- No new dependencies or migrations

In existing tests, change only the two cases in `MealRestTests` that fix the old rounding of servings: 0.333 servings in `convertsServings`, and 0.004 servings in `limitsServingsAfterConversion`. Name them in the report. Adding helpers to `RestTests` is allowed.

## 5. Acceptance criteria

1. `./mvnw verify` passes. Apart from the two cases above, the existing 479 tests are unchanged.
2. Tests compare the exact JSON of both endpoints with the architecture document.
3. A test changes the amount of an entry after its product has changed. The totals come from the old snapshot, and the snapshot stays the same.
4. Tests change an amount in g, in ml and in servings, including a product without a serving size.
5. Logging and editing with 0.3333333333 servings of 150 g both give 50.00 g. A serving amount that rounds to 0 g is rejected.
6. Tests move an entry to another day and check both days, the returned `day` and `local_date`, including a time without offset around midnight.
7. A test runs with another timezone than the one the entry was logged in. Changing only the amount keeps `local_date`.
8. Tests replace the values of an estimate, including limits, and show that the entry stays an estimate.
9. Tests reject: an empty body, only null values, `unit` without `amount`, `amount` for an estimate, `estimate` for a product entry, `estimate` together with `amount`, unknown fields on every level, and several errors at once with their paths.
10. Tests show that a rejected edit changes nothing, including `updated_at`.
11. Tests delete an entry and check the response, the day, the remaining `meal_log` row, and that a second delete, an edit and an unknown ID give `NOT_FOUND`.
12. A test sends two simultaneous edits, one of the amount and one of the time, 20 times. Both changes are kept each time.
13. A test sends an edit and a delete at the same time, 20 times. The delete succeeds, the edit gets 200 or 404, never 500, and the entry is gone.
14. Tests show that a replay of a log call returns edited entries with their new values and does not recreate deleted ones.
15. The log hygiene tests also cover failing edits and deletes.
16. `grep -rnE '\b(double|float|Double|Float)\b' backend/src` finds nothing.

## 6. Branch and commands

Work in the main checkout on branch `task/007-edit-entries`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Against the Compose stack, log one invented meal, edit and delete an entry, and check the summary after each step. Generate the password for your local `.env` yourself and never print it. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/007-edit-entries.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **For milestone 3:** a table of all public service methods that the seven MCP tools will call, with input and result types, and what is still missing for each tool
3. **Test output:** the final lines of `./mvnw verify`
4. **Example:** one request and response each for editing an amount, moving an entry, editing an estimate, deleting, and a validation error
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Deviations**
7. **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `007 done` or `007 blocked: <reason>`.
