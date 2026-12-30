# Report 007: Edit and delete entries

Result: done. All 16 acceptance criteria pass. This completes the endpoints of milestone 2.

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `meal/EntryController.java` | `PATCH` and `DELETE /entries/{id}` |
| `meal/EntryService.java` | one transaction per edit or delete: input, lock, kind of the entry, new values, day |
| `meal/EntryQueries.java` | SQL that locks, updates and deletes an entry |
| `meal/EntryInput.java` | input of an edit |
| `meal/EditResult.java`, `meal/DeleteResult.java` | results, also the JSON of the responses |
| `meal/MealRules.java` | checks of an edit, new totals from the snapshot, shared conversion of servings without rounding their number |
| `meal/EntryValues.java` | was `NewEntry`, renamed because it now also describes stored entries |
| `meal/MealService.java`, `meal/MealLogQueries.java` | the new name, and helpers visible in the package |
| `meal/DayQueries.java` | `toEntry` visible in the package |
| `meal/MealController.java` | reading an estimate is a method, shared with `EntryController` |
| `common/JsonFields.java` | `hasUnreadableFields` |

Tests, below `backend/src/test/java/sammich/`:

| File | Content |
|---|---|
| `RestTests.java` | new helpers `patch` and `delete` |
| `meal/EntryRestTests.java` | values, limits, errors, days, replays |
| `meal/EntryConcurrencyTests.java` | simultaneous edits, and an edit with a delete |
| `meal/OtherTimezoneTests.java` | new test: an edit after the timezone has changed |
| `meal/MealLogHygieneTests.java` | new test: failing edits and deletes |
| `meal/MealRestTests.java` | the two cases below |

Changed cases in existing tests, as the task allows:

- `convertsServings`: 0.333 servings are now 49.95 g and 31.47 kcal, not 49.50 g and 31.19 kcal. A row with 0.3333333333 servings was added.
- `limitsServingsAfterConversion`: 0.004 servings of 150 g are now stored as 0.60 g, not rejected.

## For milestone 3

All services are Spring beans with public methods. They throw `ValidationException` and `NotFoundException`.

| Tool | Method | Input | Result | Still missing |
|---|---|---|---|---|
| `save_product` | `ProductService.create`, or `replace` with an ID | `ProductInput`, or `UUID, ProductInput` | `SaveResult`: `Saved(product, warnings)` or `Duplicate(candidates)` | choosing the method by `productId`, mapping to `status` |
| `search_products` | `ProductService.search` | `String query, Integer limit` | `List<Candidate>` | `query` is required for the tool, but null is allowed in the service |
| `log_meal` | `MealService.log` | `MealInput`, key may be null | `LogResult`: `Logged` or `KeyConflict` | mapping `KeyConflict` to `IDEMPOTENCY_CONFLICT`. `access_token_id` is not stored yet. |
| `get_day` | `DayService.day` | `LocalDate` | `Day` | the default today: `DayCalendar.today()` |
| `update_entry` | `EntryService.edit` | `UUID, EntryInput` | `EditResult(entry, day)` | nothing in the service |
| `delete_entry` | `EntryService.delete` | `UUID` | `DeleteResult(deleted, day)` | nothing in the service |
| `set_targets` | `TargetService.replace` | `TargetsInput` | `Targets` | **Omitted values must stay**, but `replace` removes them. This needs a new service method that merges in one transaction. The summary comes from `DayService.today()`. |

Also useful:

- `ProductService.validate(ProductInput)`, `MealService.validate(MealInput)`, `EntryService.validate(EntryInput)` and `TargetService.validate(TargetsInput)` return `List<InvalidField>`. Calling them first is optional.
- `ProductService.get(UUID)` returns `Product`, `TargetService.current()` returns `Targets`, `DayService.summary(LocalDate)` returns `DaySummary`.
- For all tools: the mapping of errors to tool errors with a code. `ApiExceptionHandler` covers only REST.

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
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.EntryConcurrencyTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.OtherTimezoneTests
[INFO] Tests run: 97, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.MealRestTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.MealLogHygieneTests
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.MealConcurrencyTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.RequestHashTests
[INFO] Tests run: 24, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.DayRulesTests
[INFO] Tests run: 48, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.meal.EntryRestTests
[INFO] Tests run: 117, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseConstraintTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.SammichApplicationTests
[INFO] Tests run: 533, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  34.510 s
```

## Example

Recorded against the Compose stack with invented data: 250 g skyr and an estimated banana, logged on 2026-12-30. Responses are formatted here.

**Editing an amount:** `PATCH /api/v1/entries/afa69eca-e62d-40e2-a497-be82e20efc38`

```json
{"amount": 0.3333333333, "unit": "SERVING"}
```

200, `application/json`

```json
{
  "entry": {
    "id": "afa69eca-e62d-40e2-a497-be82e20efc38",
    "productId": "a30d3144-199b-4df9-b232-f786d040098f",
    "name": "Skyr Natur (Example Dairy)",
    "estimated": false,
    "amount": 50,
    "basis": "G",
    "kcal": 32,
    "protein": 5.5,
    "carbs": 2,
    "fat": 0.1,
    "eatenAt": "2026-12-30T08:31:17.248228Z"
  },
  "day": {
    "date": "2026-12-30",
    "timezone": "Europe/Berlin",
    "updatedAt": "2026-12-30T08:31:17Z",
    "kcal": {"consumed": 137, "target": null, "remaining": null, "percent": null},
    "protein": {"consumed": 6.8, "target": null, "remaining": null, "percent": null},
    "carbs": {"consumed": 29, "target": null, "remaining": null, "percent": null},
    "fat": {"consumed": 0.5, "target": null, "remaining": null, "percent": null},
    "entryCount": 2,
    "estimatedCount": 1
  }
}
```

**Moving the entry:** the same path

```json
{"eatenAt": "2026-12-28T20:30:00"}
```

200, `application/json`

```json
{
  "entry": {
    "id": "afa69eca-e62d-40e2-a497-be82e20efc38",
    "productId": "a30d3144-199b-4df9-b232-f786d040098f",
    "name": "Skyr Natur (Example Dairy)",
    "estimated": false,
    "amount": 50,
    "basis": "G",
    "kcal": 32,
    "protein": 5.5,
    "carbs": 2,
    "fat": 0.1,
    "eatenAt": "2026-12-28T19:30:00Z"
  },
  "day": {
    "date": "2026-12-28",
    "timezone": "Europe/Berlin",
    "updatedAt": "2026-12-30T08:31:17Z",
    "kcal": {"consumed": 32, "target": null, "remaining": null, "percent": null},
    "protein": {"consumed": 5.5, "target": null, "remaining": null, "percent": null},
    "carbs": {"consumed": 2, "target": null, "remaining": null, "percent": null},
    "fat": {"consumed": 0.1, "target": null, "remaining": null, "percent": null},
    "entryCount": 1,
    "estimatedCount": 0
  }
}
```

**Editing an estimate:** `PATCH /api/v1/entries/dfca51bd-3601-4def-b246-f31c130b5c98`

```json
{"estimate": {"description": "Large banana", "kcal": 135, "protein": 1.7, "carbs": 34, "fat": 0.5}}
```

200, `application/json`

```json
{
  "entry": {
    "id": "dfca51bd-3601-4def-b246-f31c130b5c98",
    "productId": null,
    "name": "Large banana",
    "estimated": true,
    "amount": null,
    "basis": null,
    "kcal": 135,
    "protein": 1.7,
    "carbs": 34,
    "fat": 0.5,
    "eatenAt": "2026-12-30T08:31:17.248228Z"
  },
  "day": {
    "date": "2026-12-30",
    "timezone": "Europe/Berlin",
    "updatedAt": "2026-12-30T08:31:17Z",
    "kcal": {"consumed": 135, "target": null, "remaining": null, "percent": null},
    "protein": {"consumed": 1.7, "target": null, "remaining": null, "percent": null},
    "carbs": {"consumed": 34, "target": null, "remaining": null, "percent": null},
    "fat": {"consumed": 0.5, "target": null, "remaining": null, "percent": null},
    "entryCount": 1,
    "estimatedCount": 1
  }
}
```

**Validation error:** the same path

```json
{"amount": 0, "eatenAt": "yesterday", "note": "x"}
```

400, `application/problem+json`

```json
{
  "detail": "The request is not valid.",
  "status": 400,
  "title": "Bad Request",
  "code": "VALIDATION_FAILED",
  "errors": [
    {"field": "eatenAt", "message": "must be a valid date and time such as 2026-12-29T08:15:00 or 2026-12-29T08:15:00+01:00"},
    {"field": "amount", "message": "must be at least 0.01"},
    {"field": "note", "message": "is not a known field"}
  ]
}
```

**Deleting:** `DELETE /api/v1/entries/dfca51bd-3601-4def-b246-f31c130b5c98`

200, `application/json`

```json
{
  "deleted": {
    "id": "dfca51bd-3601-4def-b246-f31c130b5c98",
    "productId": null,
    "name": "Large banana",
    "estimated": true,
    "amount": null,
    "basis": null,
    "kcal": 135,
    "protein": 1.7,
    "carbs": 34,
    "fat": 0.5,
    "eatenAt": "2026-12-30T08:31:17.248228Z"
  },
  "day": {
    "date": "2026-12-30",
    "timezone": "Europe/Berlin",
    "updatedAt": "2026-12-30T08:31:17Z",
    "kcal": {"consumed": 0, "target": null, "remaining": null, "percent": null},
    "protein": {"consumed": 0, "target": null, "remaining": null, "percent": null},
    "carbs": {"consumed": 0, "target": null, "remaining": null, "percent": null},
    "fat": {"consumed": 0, "target": null, "remaining": null, "percent": null},
    "entryCount": 0,
    "estimatedCount": 0
  }
}
```

A second delete gave 404 with `NOT_FOUND`. After every step, `GET /summary/today` matched the change: 263 kcal, 137 after the amount, 105 after the move (32 on December 28), 135 after the estimate, unchanged after the rejected edit, and 0 after the delete.

## Acceptance criteria

Tests without a class name are in `EntryRestTests`.

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`, output above: 479 existing and 54 new tests. Only the two named cases changed. |
| 2 | pass | `editsDocumentedEntry` and `deletesEntry` compare the exact text |
| 3 | pass | `recalculatesFromSnapshotAfterProductChanged` |
| 4 | pass | the same test for g, `editsDrinkInMl`, `convertsServings`, `rejectsServingWithoutServingSize` |
| 5 | pass | `convertsServings` here and in `MealRestTests`, `rejectsServings`, `loggingRejectsServingsThatRoundToZero` |
| 6 | pass | `movesEntryToAnotherDay`, `readsEatenAt` |
| 7 | pass | `OtherTimezoneTests.editKeepsDayUnlessTheTimeChanges` |
| 8 | pass | `replacesValuesOfEstimate`, `limitsEstimate`, `editsEstimateAndTimeTogether` |
| 9 | pass | `rejectsEditThatChangesNothing`, `rejectsFieldsThatDoNotFitTheEntry`, `rejectsUnknownFieldsOnEveryLevel`, `reportsAllErrorsTogether` |
| 10 | pass | `assertRejected` compares the whole row before and after each rejected edit. The clock is an hour later by then. |
| 11 | pass | `deletesEntry`, `unknownAndDeletedEntriesAreNotFound` |
| 12 | pass | `EntryConcurrencyTests.keepsBothOfTwoSimultaneousEdits`, 20 pairs. `keepsBothOfTwoEditsThatWaitForTheSameEntry` also forces the overlap. |
| 13 | pass | `EntryConcurrencyTests.deleteWinsAgainstSimultaneousEdit`, 20 pairs |
| 14 | pass | `replayReturnsEditedEntriesAndDoesNotRecreateDeletedOnes` |
| 15 | pass | `MealLogHygieneTests.failedEditsAndDeletesLeaveNoMealDataInLog`. In Compose, the logs of both containers contained no product name, description or key. |
| 16 | pass | the `grep` finds nothing |

For 12 and 13, I removed `FOR UPDATE` in a temporary copy: all three concurrency tests failed.

## Deviations

None from the wording of the task. Where the documents leave a detail open:

- **`SERVING` is rejected if the product's basis has changed** between g and ml since the entry was logged, with an error for `unit`. Otherwise a serving in ml would be calculated with values per 100 g. The architecture document does not mention this case. Editing in `BASE` still works.
- **Errors come in three steps:** first everything that needs no stored data, then whether the fields fit the kind of entry, then the conversion of servings. An invalid body for an unknown ID is therefore a 400, a valid one a 404.
- **Field names of errors:** an edit that sets nothing, and `estimate` together with `amount` or `unit`, are rules about several fields, so `field` is null. `unit` without `amount` is reported as `amount`, because that is what is missing.
- **An edit with the same values is stored too** and changes `updated_at`. If it contains `eatenAt`, `local_date` is set again in the current timezone.
- **Zero or negative servings** are rejected before the entry is read, with "must be greater than 0".

## Open problems

- **Servings with more than 10 decimals are rejected**, for logging and editing, by the existing limit in `Numbers`. A client that sends 1/3 as 0.3333333333333333 gets a 400 with a clear message. Milestone 3 should either say so in the tool description or allow more decimals.
- **`set_targets`** needs the new service method named above.

Cleanup: the stack, its volume and the generated `.env` were removed. The image `sammich-app` remains in the local Docker cache.
