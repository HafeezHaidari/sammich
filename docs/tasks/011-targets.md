# Task 011: Suggest and plan targets

You are a worker on Sammich, a self-hosted nutrition tracker. Targets can be set from today on, and the MCP server offers seven tools. This task adds a start date, a history, warnings, and a suggestion that the server calculates from body data.

## 1. Goal and context

The user tells Claude their height, weight, year of birth, routine and goal. The server calculates targets with a published formula. Claude shows them, and they are saved only after the user has agreed. Unsafe values are rejected with a clear reason.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Data model" (`targets`), "Day summary", "MCP tools", "Targets and days", "Suggested targets", "Errors"
3. `docs/DECISIONS.md`: "Targets"
4. `docs/reports/010-mcp-server.md`, sections "How it works" and "Tool texts"
5. The existing code in `backend/src/main/java/sammich/targets/`, `meal/` and `mcp/`, and its tests

## 2. Scope

You may create or change only:

- `backend/src/main/java/**` and `backend/src/main/resources/application.yaml` (server instructions)
- `backend/src/test/**`
- `docs/reports/011-targets.md`

There is no migration, because the table already has `effective_from`.

Build the following.

**Start date and history**
- `set_targets` and `PUT /targets` accept `effectiveFrom`. `get_targets` and `GET /targets/history` return current, upcoming and past targets. `DELETE /targets/{date}` removes targets that have not started yet.

**Warnings and limits for targets**
- `TARGETS_MISMATCH`, `LOW_ENERGY`, and the rejection below 800 kcal, for MCP and REST.

**Suggestion**
- `suggest_targets` as described under "Suggested targets". It stores nothing.
- All limits, factors and constants are in one class, each with its source in a comment.

**Summary**
- `targetsSet` in every day summary.

**Tool descriptions**
- `suggest_targets` and the server instructions say this plainly:
  - Missing inputs are asked for in the conversation and never guessed.
  - The user describes their daily routine, and it is matched to one of the activity levels. The descriptions of the levels are part of the schema.
  - The suggestion is shown to the user together with its assumptions and warnings.
  - `set_targets` is called only after the user has explicitly agreed to the values.
  - All calculations come from the server.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. Names, formulas, rounding, limits and codes are binding.
- `CLAUDE.md`, all rules. Body data is as sensitive as meal data: it is not stored and never appears in a log.

## 4. Non-goals

- No storage of height, weight, birth year or goal
- No REST endpoint for suggestions and no dashboard
- No weight log and no automatic adjustment. They follow in milestone 7.
- No other formulas, no body fat, no custom activity factors or macro ratios
- No change of past targets

**Existing tests** may change only where the contract changed: `targetsSet` in day summaries, the response of `PUT /targets`, the result of `set_targets`, targets below 800 kcal, and the reviewed tool list. List every changed test in the report.

## 5. Acceptance criteria

1. `./mvnw verify` passes. Existing tests changed only as described above.
2. These examples give exactly these results, with a clock in 2026:

   | Sex | Height | Weight | Born | Activity | Goal, kg per week | Resting | Maintenance | kcal | Protein | Carbs | Fat |
   |---|---|---|---|---|---|---|---|---|---|---|---|
   | male | 180 | 85 | 1990 | `LIGHT` | lose 0.5 | 1800 | 2880 | 2330 | 136 | 271 | 78 |
   | female | 165 | 62 | 1994 | `SEDENTARY` | maintain | 1330 | 1862 | 1860 | 99 | 227 | 62 |
   | female | 160 | 55 | 1980 | `SEDENTARY` | lose 0.38 | 1159 | 1623 | 1200 | 88 | 122 | 40 |
   | male | 175 | 130 | 1976 | `SEDENTARY` | lose 1 | 2149 | 3008 | 1910 | 147 | 187 | 64 |
   | male | 183 | 72 | 2001 | `MODERATE` | gain 0.25 | 1744 | 3139 | 3410 | 115 | 481 | 114 |

3. Female, 160 cm, 55 kg, born 1980, `SEDENTARY`, lose 0.5 kg is rejected. The message contains the calculated 1070 kcal, the limit of 1200 kcal and the highest possible rate of 0.38 kg per week.
4. Tests cover every limit of the inputs on both sides, including age 18 and 19, a weekly rate of exactly 1 kg and 1% of the weight, 0.5% for gaining, a BMI of 18.5 for losing, and a missing or superfluous rate.
5. A test goes through the whole range of allowed inputs in steps. Carbs are never negative, 4 × protein + 4 × carbs + 9 × fat differs from the kcal value by at most 5, and no suggestion is below the limits.
6. A test shows that a suggestion changes nothing in any table.
7. With a controlled clock, a test changes targets on a Wednesday and shows Monday to Sunday: the days before keep the old targets, Wednesday and later days have the new ones, and days before the first target have none and `targetsSet` false.
8. Tests cover `effectiveFrom`: today, tomorrow, 365 and 366 days ahead, yesterday, an invalid date, omitted values taken from the targets that apply on that day, a second call for the same day, and upcoming targets that stay when today's targets change.
9. Tests cover both warnings on both sides of their limits, no `TARGETS_MISMATCH` unless all four values are set, and the rejection of 799 kcal for MCP and REST.
10. Tests cover `get_targets` and `GET /targets/history` without targets, with current, upcoming and past ones, and the limit of 100.
11. Tests cover `DELETE /targets/{date}` for upcoming, current, past and unknown dates, and the permissions of both new endpoints.
12. Logging, editing and reading work without any targets, and `targetsSet` is false. With only one value set it is true.
13. Tests with a real MCP client call the new tools. Unknown fields, wrong types and missing fields are rejected with their paths, and the reviewed tool list is updated.
14. The log hygiene tests cover suggestions, successful and rejected. No height, weight, year or result appears in the log.
15. `grep -rnE '\b(double|float|Double|Float)\b' backend/src` finds nothing.

## 6. Branch and commands

Work in the main checkout on branch `task/011-targets`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Call the new tools once with the MCP Inspector against the Compose stack, with invented data. Generate the passwords for your local `.env` yourself and never print them or a token. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/011-targets.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **Changed existing tests:** each with its reason
3. **Tool texts:** new and changed descriptions and the server instructions, in full
4. **Test output:** the final lines of `./mvnw verify`
5. **Example:** the result of a suggestion, a rejected one, `set_targets` with a warning, and `get_targets`
6. **Acceptance criteria:** each number with pass or fail and how you checked it
7. **Deviations**
8. **Open problems**, including inputs for which the result could be harmful or misleading

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `011 done` or `011 blocked: <reason>`.
