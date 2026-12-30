# Task 005: Timezone, targets and days

You are a worker on Sammich, a self-hosted nutrition tracker. Products, the error format and the test setup exist. Entries cannot be logged through the API yet; that follows in task 006.

## 1. Goal and context

The API answers "How much did I eat today, and what is left?". This includes the configured timezone, daily targets, the summary for the widget, a single day with its entries, and a range of days.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Data model" (`meal_entry`, `targets`), "Calculation rules", "Shared JSON" (day summary, day, entry), "REST API" with "Targets and days", "Configuration"
3. `docs/reports/004-products.md`, section "Patterns". Follow them.
4. The existing code in `backend/src/main/java/sammich/` and its tests

## 2. Scope

You may create or change only:

- `backend/src/main/java/**` and `backend/src/test/java/**`
- `backend/src/main/resources/application.yaml`
- `compose.yaml` and `.env.example`, only for `SAMMICH_TIMEZONE`
- `docs/reports/005-targets-and-days.md`

Build the following.

**Timezone**
- `SAMMICH_TIMEZONE`, default `Europe/Berlin`. An invalid or blank value stops startup with a message that names the variable, in the same style as the database password check.
- One shared component answers "which day is it now" and "which day does this instant belong to". Nothing else uses a zone. Task 006 uses it to store `local_date`.

**Targets**
- `GET /api/v1/targets` and `PUT /api/v1/targets`.
- Two simultaneous `PUT` requests on the same day both succeed, and one row exists.

**Days**
- `GET /api/v1/summary/today`, `GET /api/v1/days/{date}` and `GET /api/v1/days?from=&to=`.
- The service offers the summary of a day and the full day separately, because logging, editing and the MCP tools will return them.
- All rounding, remaining values and percentages follow "Calculation rules" and are calculated in one place.
- The range needs a fixed number of SQL queries, regardless of its length.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. JSON field names, rounding and error codes are binding.
- `CLAUDE.md`, all rules

## 4. Non-goals

- No logging, editing or deleting of entries. Tests insert entries with SQL.
- No partial change of targets. It follows with the MCP tools.
- No authentication or MCP
- No new dependencies or migrations, and no changes to existing tests. Adding helpers to `RestTests` is allowed.

## 5. Acceptance criteria

1. `./mvnw verify` passes. The existing 268 tests are unchanged.
2. Tests compare the exact JSON of all endpoints with the architecture document, including null fields and numbers without trailing zeros.
3. The example day summary in the architecture document is reproduced exactly from inserted entries and targets, with a fixed clock.
4. Unit tests cover the calculation: rounding at .5 for kcal and at .05 for macros, a negative remaining value, more than 100 percent, a missing target, and a day without entries.
5. A test shows that rounding happens after adding: three entries with 0.33 g of protein each give 1 g, not 0.9 g.
6. With a controlled clock, tests show the change of day in Berlin in winter (23:00 UTC) and in summer (22:00 UTC), and on both days of the clock change in 2026 (29 March and 25 October).
7. A test runs the application with another timezone and gets a different "today" for the same instant. Tests show that an invalid and a blank timezone stop startup, with a message that names the variable.
8. Tests show that new targets apply from today on, that earlier days keep their old targets, that days before the first targets have none, and that a second `PUT` on the same day replaces the first.
9. Tests cover the rules for dates and ranges on both sides of each limit, including `from` after `to`, 92 and 93 days, an invalid date, 29 February in a leap year and in a normal year, and dates before 2000 and after 2099.
10. A test counts the SQL queries of the range endpoint and gets the same number for 1 day and for 92 days.
11. Two simultaneous `PUT /targets` requests both get 200, and one row exists. The test repeats this like the one for products.
12. In Compose, `SAMMICH_TIMEZONE` reaches the application, and the default applies without it.
13. `grep -rnE '\b(double|float|Double|Float)\b' backend/src` finds nothing.

## 6. Branch and commands

Work in the main checkout on branch `task/005-targets-and-days`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Generate the password for your local `.env` yourself and never print it. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/005-targets-and-days.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **For task 006:** in at most ten lines, which components logging and editing should use for the day of an instant, the day summary and the entry JSON
3. **Test output:** the final lines of `./mvnw verify`
4. **Example:** one request and response for each endpoint
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Deviations**
7. **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `005 done` or `005 blocked: <reason>`.
