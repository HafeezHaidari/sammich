# Report 006: Log meals

Result: done. All 15 acceptance criteria pass.

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `meal/MealController.java` | `POST /meals`, requires the key, 201 or 200 |
| `meal/MealService.java` | one transaction per call: input, key, products, entries, duplicates |
| `meal/MealRules.java` | limits, reading of `eatenAt`, conversion of servings, entry totals |
| `meal/RequestHash.java` | unambiguous form of the content and its SHA-256 |
| `meal/MealLogQueries.java` | SQL that stores log calls and entries, and finds keys and duplicates |
| `meal/MealInput.java`, `meal/ItemInput.java`, `meal/EstimateInput.java`, `meal/Unit.java` | input of the service |
| `meal/LogResult.java` | outcome: `Logged` or `KeyConflict` |
| `meal/NewEntry.java` | values of an entry before it is stored |
| `meal/DayQueries.java` | new query for the entries of a log call |
| `meal/DayService.java` | first allowed day is visible in the package |
| `meal/Totals.java` | comment only, now also used for entries |
| `common/DayCalendar.java` | `instantOf` reads a time without offset |
| `common/JsonFields.java` | nested objects, arrays and UUIDs, errors with paths |
| `common/ErrorCode.java`, `common/ApiExceptionHandler.java` | `IDEMPOTENCY_CONFLICT`, 409 |

Tests, below `backend/src/test/java/sammich/`:

| File | Content |
|---|---|
| `RestTests.java` | new helper `createProduct` |
| `meal/MealRestTests.java` | values, limits, errors, `eatenAt`, replays, possible duplicates |
| `meal/MealConcurrencyTests.java` | simultaneous calls with the same key |
| `meal/RequestHashTests.java` | what the hash distinguishes |
| `meal/MealLogHygieneTests.java` | failing requests leave no meal data in the log |

## For task 007

1. `MealRules.totals(per100, amount)` recalculates an entry from its stored snapshot.
2. `MealRules.productEntry` takes the product's current values, so do not use it for editing.
3. `MealRules.eatenAt(text, calendar, now, errors)` reads and checks a new time. Truncate the result to microseconds, then set `local_date` with `DayCalendar.dayOf`.
4. The checks of amounts and estimates in `MealRules` are private and take a path. Give them the path of the new request.
5. Servings of an entry need the serving size, which is not in the snapshot. See "Open problems".
6. `JsonFields.object`, `uuid` and `constant` read the body, and `throwIfInvalid` is called only on the outermost one.
7. `DayQueries.toEntry` maps a stored row to `Entry`, and `DayService.summary(date)` sees changes of the open transaction.
8. Leave `created_at` alone: it holds the order of the request. Never delete `meal_log` rows.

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
[INFO] Tests run: 96, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.MealRestTests
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.MealLogHygieneTests
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.MealConcurrencyTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.RequestHashTests
[INFO] Tests run: 24, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.DayRulesTests
[INFO] Tests run: 117, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseConstraintTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.SammichApplicationTests
[INFO] Tests run: 479, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  26.202 s
```

## Example

Recorded against the Compose stack with invented data. Responses are formatted here.

**New meal:** `POST /api/v1/meals`

```json
{
  "idempotencyKey": "5f0c2f0e-breakfast",
  "items": [
    {"productId": "4d30d976-7bc8-4fe8-b728-bbcbd51b40d2", "amount": 250},
    {"estimate": {"description": "Banana", "kcal": 105, "protein": 1.3, "carbs": 27, "fat": 0.4}}
  ]
}
```

201, `application/json`

```json
{
  "mealLogId": "9e410076-fe92-46ed-b7e5-969ab469af66",
  "replayed": false,
  "possibleDuplicateOf": null,
  "entries": [
    {
      "id": "76b9b21a-b870-47f6-8c94-0337a107ab0f",
      "productId": "4d30d976-7bc8-4fe8-b728-bbcbd51b40d2",
      "name": "Skyr Natur (Example Dairy)",
      "estimated": false,
      "amount": 250,
      "basis": "G",
      "kcal": 158,
      "protein": 27.5,
      "carbs": 10,
      "fat": 0.5,
      "eatenAt": "2026-12-30T08:18:30.903752Z"
    },
    {
      "id": "f7a57fa6-0bbb-4155-b19c-4cb96168acc1",
      "productId": null,
      "name": "Banana",
      "estimated": true,
      "amount": null,
      "basis": null,
      "kcal": 105,
      "protein": 1.3,
      "carbs": 27,
      "fat": 0.4,
      "eatenAt": "2026-12-30T08:18:30.903752Z"
    }
  ],
  "day": {
    "date": "2026-12-30",
    "timezone": "Europe/Berlin",
    "updatedAt": "2026-12-30T08:18:30Z",
    "kcal": {"consumed": 263, "target": null, "remaining": null, "percent": null},
    "protein": {"consumed": 28.8, "target": null, "remaining": null, "percent": null},
    "carbs": {"consumed": 37, "target": null, "remaining": null, "percent": null},
    "fat": {"consumed": 0.9, "target": null, "remaining": null, "percent": null},
    "entryCount": 2,
    "estimatedCount": 1
  }
}
```

`GET /summary/today` then returned the same values.

**Replay:** the same request with `"amount": 250.0`

200, `application/json`. The body is the one above with `"replayed": true`.

**Conflict:** the same key with `"amount": 200`

409, `application/problem+json`

```json
{
  "detail": "This idempotency key was already used for a different meal.",
  "status": 409,
  "title": "Conflict",
  "code": "IDEMPOTENCY_CONFLICT"
}
```

**Validation error:**

```json
{
  "idempotencyKey": "5f0c2f0e-lunch",
  "items": [
    {"productId": "4d30d976-7bc8-4fe8-b728-bbcbd51b40d2", "amount": 0},
    {"estimate": {"description": "Apple", "kcal": 50, "protein": 0, "carbs": 12, "fiber": 2}}
  ]
}
```

400, `application/problem+json`

```json
{
  "detail": "The request is not valid.",
  "status": 400,
  "title": "Bad Request",
  "code": "VALIDATION_FAILED",
  "errors": [
    {"field": "items[0].amount", "message": "must be at least 0.01"},
    {"field": "items[1].estimate.fat", "message": "is required"},
    {"field": "items[1].estimate.fiber", "message": "is not a known field"}
  ]
}
```

## Acceptance criteria

Tests without a class name are in `MealRestTests`.

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`, output above: 375 existing and 104 new tests. Existing test classes are unchanged, `RestTests` only gained a helper. |
| 2 | pass | `logsDocumentedMeal` compares the exact text of both responses, and the stored totals and snapshot |
| 3 | pass | `convertsServings`, `logsDrinkInMl`, `rejectsServingWithoutServingSize` |
| 4 | pass | `laterChangeOfProductDoesNotChangeEntries` |
| 5 | pass | `acceptsAmount`, `rejectsAmount`, `limitsServingsAfterConversion`, `limitsNumberOfItems`, `limitsDescription`, `acceptsValuesOfEstimate`, `rejectsValuesOfEstimate`, `limitsKey` |
| 6 | pass | `oneInvalidItemStoresNothing`, `reportsAllErrorsTogether`, `reportsAllErrorsAboutStoredProductsTogetherAndStoresNothing`, `rejectsUnknownFieldsOnEveryLevel` |
| 7 | pass | `readsEatenAt`, `rejectsEatenAt`, `usesCurrentTimeWithoutEatenAt` |
| 8 | pass | `replaysSameContent`, `rejectsSameKeyWithDifferentContent`, `comparesEatenAtAsInstant`, `replayReturnsRemainingEntriesAndDoesNotRecreateDeletedOnes` |
| 9 | pass | the first two tests in `MealConcurrencyTests`, 20 pairs each |
| 10 | pass | `secondCallStoresMealIfFirstOneFailsAfterInsertingItsKey`. A trigger holds the first call after its key is inserted. The test sees in `pg_locks` that the second one waits, and then lets the first one fail. |
| 11 | pass | `flagsSameContentWithinTenMinutes`, `flagsNewestMealThatStillHasEntries`, `doesNotFlagDeletedOrDifferentMeal` |
| 12 | pass | `keepsOrderOfItems` with 30 items at the same time |
| 13 | pass | `RequestHashTests.descriptionCannotImitateFollowingItems`, including a description that contains exactly the form of the following item |
| 14 | pass | `MealLogHygieneTests`, including database errors in both tables. In Compose, the logs of both containers contained no product name, description or key. |
| 15 | pass | the `grep` finds nothing |

## Deviations

None from the wording of the task. Where the documents leave a detail open:

- **The number of servings is rounded to 2 decimals before the conversion**, because "Log request" says that `amount` is rounded. A third of a serving sent as 0.333 counts as 0.33. See "Open problems".
- **The hash uses the numbers as sent, not rounded.** 250 and 250.0 are the same content, 250 and 250.001 are not, although both are stored as 250.00.
- **Also the same content:** a missing `unit` and `BASE`, spaces around a description, and two spellings of the same instant in `eatenAt`.
- **Errors come in two steps.** Everything that can be checked without the database is reported together. Unknown products, missing serving sizes and the limit after converting servings follow only once the rest is valid, because the key is checked in between.
- **Field names of errors:** an item with both `productId` and `estimate` is reported as `items[0]`, an item with neither as `items[0].productId`. `amount` is not allowed for estimates, like `unit`.
- **A wrong type gives one error.** Errors about missing values inside an unreadable object are left out.
- **`eatenAt` is read strictly.** Seconds may be missing. Offsets need the form `+01:00` or `Z`, so `+0100` is rejected. So are February 30 and 24:00.
- **`eatenAt` in responses has up to six decimals** when it defaults to now, because the contract only shortens `updatedAt`.
- **Exactly 10 minutes** still count as a possible duplicate.
- **The key is compared exactly**, so surrounding spaces belong to it.

## Open problems

- **Fractions of servings:** if 0.333 servings should count exactly, "Log request" has to say that only the resulting amount is rounded. The change is one line in `MealRules.productEntry`, plus one for the lower limit.
- **`SERVING` in `update_entry` (task 007):** the entry stores no serving size, but the rules say that editing never uses the current product. The task has to decide where the serving size comes from.
- **Changing the timezone between a call and its retry:** an `eatenAt` without offset then means another instant, so the retry gets a 409. Without `eatenAt`, the replay returns the day in the new timezone. Nothing is stored twice.
- **Size of the request:** all items are read before their number is checked. This belongs to the size limit planned for milestone 3.

Cleanup: the stack, its volume and the generated `.env` were removed. The image `sammich-app` remains in the local Docker cache.
