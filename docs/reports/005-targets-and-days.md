# Report 005: Timezone, targets and days

Result: done. All 13 acceptance criteria pass.

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `common/DayCalendar.java` | today, the day of an instant and the name of the timezone. The only place with a zone. |
| `common/TimezoneCheck.java` | stops startup on an invalid or blank `SAMMICH_TIMEZONE`, before the database is contacted |
| `targets/Targets.java`, `targets/TargetsInput.java` | types of the service |
| `targets/TargetRules.java` | rounding and limits of targets |
| `targets/TargetService.java` | current targets, replace from today on |
| `targets/TargetController.java` | `GET` and `PUT /targets` |
| `meal/DaySummary.java`, `meal/Progress.java`, `meal/Day.java`, `meal/Entry.java` | types of the service, in the shape of "Shared JSON" |
| `meal/Totals.java` | exact sums or targets inside the package |
| `meal/DayRules.java` | the only place for output rounding, remaining values and percentages |
| `meal/DayQueries.java` | SQL for the totals of a range and the entries of a day |
| `meal/DayService.java` | summary of today or any day, full day, range |
| `meal/DayController.java` | the three `GET` endpoints |

Other files:

| File | Content |
|---|---|
| `compose.yaml`, `.env.example` | `SAMMICH_TIMEZONE` |
| `backend/src/test/java/sammich/RestTests.java` | three helpers that insert entries, meal logs and targets |
| `backend/src/test/java/sammich/TestClock.java` | clock that tests can set |
| `common/DayCalendarTests.java`, `common/TimezoneStartupTests.java` | change of day, startup with an invalid timezone |
| `meal/DayRulesTests.java`, `meal/DayRestTests.java` | calculation, REST tests of days |
| `meal/OtherTimezoneTests.java`, `meal/RangeQueryCountTests.java` | another timezone, number of SQL queries |
| `targets/TargetRestTests.java` | REST tests of targets |

## For task 006

1. `DayCalendar.dayOf(instant)` gives `local_date`. For an `eatenAt` without offset, add a method there, so no other class needs the zone.
2. `DayService.summary(date)` gives `day` in the log response. Called inside the writing transaction, it sees the new entries.
3. `DayService.day(date)` includes the entries. Do not call it inside a writing transaction, because its isolation level is then ignored.
4. `Entry` is the entry JSON. Read stored rows through `DayQueries` (its mapper `toEntry` rounds), and add a query by `meal_log_id` there.
5. `DayRules` only rounds for output. The stored entry total (2 decimals) is not there yet.
6. Entries of one log call with equal `eaten_at` and `created_at` are ordered by their random ID, see "Open problems".
7. `DayService.summary(date)` accepts any date. Only `day` and `range` enforce the years 2000 to 2099.
8. Tests: import `TestClock.Configuration` and set the time with `TestClock.set`.
9. Never name a package `target`: `.gitignore` excludes such directories.

## Test output

`./mvnw verify`:

```text
[INFO] Tests run: 22, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.targets.TargetRestTests
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseSchemaTests
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabasePasswordCheckTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.product.LogHygieneTests
[INFO] Tests run: 80, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.product.LabelRulesTests
[INFO] Tests run: 50, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.product.ProductRestTests
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.common.TimezoneStartupTests
[INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.common.DayCalendarTests
[INFO] Tests run: 40, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.DayRestTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.RangeQueryCountTests
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.OtherTimezoneTests
[INFO] Tests run: 24, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.DayRulesTests
[INFO] Tests run: 117, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseConstraintTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.SammichApplicationTests
[INFO] Tests run: 375, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  25.542 s
```

## Example

Recorded against the Compose stack with one invented entry. Responses are formatted here. All have status 200 and `application/json`.

**`PUT /api/v1/targets`** with `{"kcal": 2200, "protein": 150, "fat": 70}`

```json
{"effectiveFrom": "2026-12-30", "kcal": 2200, "protein": 150, "carbs": null, "fat": 70}
```

**`GET /api/v1/targets`** returns the same. Before the `PUT`, all five fields were null.

**`GET /api/v1/summary/today`**

```json
{
  "date": "2026-12-30",
  "timezone": "Europe/Berlin",
  "updatedAt": "2026-12-30T08:05:38Z",
  "kcal": {"consumed": 105, "target": 2200, "remaining": 2095, "percent": 5},
  "protein": {"consumed": 1.3, "target": 150, "remaining": 148.7, "percent": 1},
  "carbs": {"consumed": 27, "target": null, "remaining": null, "percent": null},
  "fat": {"consumed": 0.4, "target": 70, "remaining": 69.6, "percent": 1},
  "entryCount": 1,
  "estimatedCount": 1
}
```

**`GET /api/v1/days/2026-12-30`** returns the fields above, followed by:

```json
{
  "entries": [
    {
      "id": "d538ca6a-cd56-499f-9ddd-c9d3e05eb860",
      "productId": null,
      "name": "Banana",
      "estimated": true,
      "amount": null,
      "basis": null,
      "kcal": 105,
      "protein": 1.3,
      "carbs": 27,
      "fat": 0.4,
      "eatenAt": "2026-12-30T07:15:00Z"
    }
  ]
}
```

**`GET /api/v1/days?from=2026-12-29&to=2026-12-30`** (the second day equals the summary above)

```json
{
  "days": [
    {
      "date": "2026-12-29",
      "timezone": "Europe/Berlin",
      "updatedAt": "2026-12-30T08:05:38Z",
      "kcal": {"consumed": 0, "target": null, "remaining": null, "percent": null},
      "protein": {"consumed": 0, "target": null, "remaining": null, "percent": null},
      "carbs": {"consumed": 0, "target": null, "remaining": null, "percent": null},
      "fat": {"consumed": 0, "target": null, "remaining": null, "percent": null},
      "entryCount": 0,
      "estimatedCount": 0
    },
    {"date": "2026-12-30", "…": "…"}
  ]
}
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`, output above: 268 existing and 107 new tests. Existing test classes are unchanged, `RestTests` only gained helpers. |
| 2 | pass | tests named `…Documented…`, `returnsDayWithoutEntries`, `secondPutOnSameDayReplacesAllValues`. They compare the exact response text. |
| 3 | pass | `returnsDocumentedSummary` |
| 4 | pass | `DayRulesTests` |
| 5 | pass | `roundsAfterAdding` |
| 6 | pass | `changesDayAtMidnightInBerlin` and, through REST, `startsNewDayAtMidnightInBerlin`, with the last second and the first second of the days |
| 7 | pass | `OtherTimezoneTests` with Pacific/Auckland and `usesBerlinByDefault` at the same instant; `TimezoneStartupTests` |
| 8 | pass | `newTargetsApplyFromTodayOn`, `secondPutOnSameDayReplacesAllValues` |
| 9 | pass | `acceptsDate`, `rejectsDate`, `limitsRangeTo92Days`, `rejectsRangeThatEndsBeforeItStarts`, `requiresBothDatesOfRange` |
| 10 | pass | `RangeQueryCountTests` counts every statement at the JDBC level: 1 for 1 day and 1 for 92 days. `countsBothQueriesOfDay` shows that the counter also counts more than one. |
| 11 | pass | `acceptsBothOfTwoSimultaneousRequests`, 20 pairs started together |
| 12 | pass | In Compose, without the variable: `Europe/Berlin`. With `Pacific/Kiritimati` in `.env`: the summary names it. With a blank value: the application stops and names the variable. |
| 13 | pass | the `grep` finds nothing |

## Deviations

- **The package is `sammich.targets`, not `target`.** `.gitignore` excludes every directory named `target`, so the code would have been missing from the commit. `.gitignore` is outside the scope.
- **The startup message uses Spring Boot's own exception for invalid configuration values.** An own failure analyzer has to be registered in `META-INF/spring.factories`, which is outside the scope. The output has the same form as for the password: a short description without a stack trace. It also shows the invalid value.
- **A blank value in `.env` stops the application**, also in Compose. Only a missing variable gives the default. Compose passes the variable on without a default of its own, so the default exists once, in `DayCalendar`.

Where the documents leave a detail open:

- **After all targets were removed,** `GET /targets` returns the day of the removal as `effectiveFrom` with four null values, like the response of the `PUT`. All five fields are null only if no row applies.
- **`PUT /targets` with `{}`** is accepted and removes all targets, because omitted values become null.
- **Timezones** may be anything Java accepts, including fixed offsets such as `+02:00`. Names are case-sensitive, and surrounding spaces are invalid.
- **Dates are read strictly.** `2026-1-5` and `+2026-12-29` are invalid.
- **Errors of the format and errors of the limits** are reported separately: if one date cannot be read, the limits of the other are not checked yet.

## Open problems

- **Order inside one log call:** entries of the same call share `eaten_at`, and probably `created_at`. The contract does not say how they are ordered then, and no column stores the position. Today the order is stable, but random. Task 006 can solve it without a migration by giving the items increasing `created_at` values, one microsecond apart.
- **No lower limit for `eatenAt`:** the contract only rejects times more than 24 hours in the future. An entry before 2000 could be stored, but its day could not be read through `GET /days/{date}`. Task 006 needs a decision.
- **Consistency of `GET /days/{date}`** between its two queries relies on the isolation level. No test covers a write between them.

Cleanup: the stack, its volume and the generated `.env` were removed. The image `sammich-app` remains in the local Docker cache.
