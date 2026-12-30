# Report 004: Products, errors and log hygiene

Result: done. All twelve acceptance criteria pass.

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `common/ApiException.java` | error with extra response properties, thrown by controllers |
| `common/ApiExceptionHandler.java` | turns every error into `application/problem+json`, also as the `/error` page, and logs unexpected errors without their messages |
| `common/ClockConfiguration.java` | the `Clock` bean |
| `common/ErrorCode.java` | the error codes in use so far |
| `common/InvalidField.java` | one validation error: `field` and `message` |
| `common/JsonConfiguration.java` | writes numbers without trailing zeros or exponent |
| `common/JsonFields.java` | reads a JSON body field by field and collects all errors |
| `common/NotFoundException.java`, `common/ValidationException.java` | errors thrown by services |
| `common/Numbers.java` | digit limit, checked before any arithmetic |
| `common/Texts.java` | trimming, length and storable characters |
| `product/Basis.java`, `Nutrients.java`, `Product.java`, `Candidate.java`, `ProductInput.java`, `LabelWarning.java`, `SaveResult.java` | types of the service, without web or JPA types |
| `product/LabelRules.java` | conversion, limits and warnings of "Label input" |
| `product/ProductEntity.java`, `ProductRepository.java` | JPA mapping, only visible in the package |
| `product/CandidateQueries.java` | SQL for search and duplicates, with the newest entry |
| `product/ProductService.java` | create, replace, get, search |
| `product/ProductController.java` | the four endpoints |

Other files:

| File | Content |
|---|---|
| `backend/src/main/resources/application.yaml` | `logServerErrorDetail=false` for the connection pool, two log levels |
| `compose.yaml` | `db` command with `log_error_verbosity=terse` and `log_min_error_statement=panic` |
| `backend/src/test/java/sammich/RestTests.java` | base class for REST tests |
| `backend/src/test/java/sammich/product/LabelRulesTests.java` | unit tests of limits, conversion and warnings |
| `backend/src/test/java/sammich/product/ProductRestTests.java` | REST tests against PostgreSQL |
| `backend/src/test/java/sammich/product/LogHygieneTests.java` | failing requests leave no names or values in the log |

## Patterns

1. One package per feature. Only the service and its records are public.
2. Services take and return records, throw `ValidationException` or `NotFoundException`, and know nothing about HTTP.
3. An expected outcome such as a duplicate is a result type (`SaveResult`). The controller turns it into an `ApiException`.
4. Controllers read bodies with `JsonFields`, then call `throwIfInvalid(service.validate(input))`. Do not use `@RequestBody`: it stops at the first error.
5. Controllers declare `produces` and `consumes`, so a 406 or 415 comes before anything is stored.
6. Check `Numbers.hasAllowedDigits` before calculating, and use `Texts` for every text from a client.
7. Database constraints decide about races. Catch the violation outside the transaction and compare the constraint name.
8. Never log or return an exception's message. New codes go into `ErrorCode` and the `switch` in `ApiExceptionHandler`.
9. REST tests extend `RestTests` and use `assertProblem` for errors. Rules get plain unit tests.

## Test output

`./mvnw verify`:

```text
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseSchemaTests
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabasePasswordCheckTests
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.product.LogHygieneTests
[INFO] Tests run: 80, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.product.LabelRulesTests
[INFO] Tests run: 50, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.product.ProductRestTests
[INFO] Tests run: 117, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabaseConstraintTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.SammichApplicationTests
[INFO] Tests run: 268, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  13.537 s
```

## Example

Recorded against the Compose stack. Responses are formatted here.

**Create with a warning:** `POST /api/v1/products`

```json
{"name": "Skyr Natur", "brand": "Example Dairy", "basis": "G", "kcal": 264, "protein": 11, "carbs": 4, "fat": 0.2, "servingSize": 150}
```

201, `application/json`

```json
{
  "product": {
    "id": "b85c03ff-690d-4996-9ed2-3b5b81f4c804",
    "name": "Skyr Natur",
    "brand": "Example Dairy",
    "basis": "G",
    "per100": {"kcal": 264, "protein": 11, "carbs": 4, "fat": 0.2, "fibre": null, "polyols": null},
    "servingSize": 150
  },
  "warnings": [
    {"code": "POSSIBLE_KJ_VALUE", "message": "The energy value looks like kJ. Check that the kcal value of the label was used."}
  ]
}
```

**Duplicate:** `POST /api/v1/products`

```json
{"name": "skyr natur", "brand": "Example Dairy", "basis": "G", "kcal": 63, "protein": 11, "carbs": 4, "fat": 0.2}
```

409, `application/problem+json`

```json
{
  "detail": "A product with this name and brand already exists.",
  "status": 409,
  "title": "Conflict",
  "code": "DUPLICATE_PRODUCT",
  "candidates": [
    {
      "id": "b85c03ff-690d-4996-9ed2-3b5b81f4c804",
      "name": "Skyr Natur",
      "brand": "Example Dairy",
      "basis": "G",
      "per100": {"kcal": 264, "protein": 11, "carbs": 4, "fat": 0.2, "fibre": null, "polyols": null},
      "servingSize": 150,
      "lastLoggedAt": null,
      "lastAmount": null
    }
  ]
}
```

**Search:** `GET /api/v1/products?query=Skir%20Natur`

200, `application/json`

```json
{
  "candidates": [
    {
      "id": "b85c03ff-690d-4996-9ed2-3b5b81f4c804",
      "name": "Skyr Natur",
      "brand": "Example Dairy",
      "basis": "G",
      "per100": {"kcal": 264, "protein": 11, "carbs": 4, "fat": 0.2, "fibre": null, "polyols": null},
      "servingSize": 150,
      "lastLoggedAt": null,
      "lastAmount": null
    }
  ]
}
```

**Validation error:** `POST /api/v1/products`

```json
{"name": "Skyr", "basis": "G", "kcal": -1, "protein": 11, "carbs": 4, "fiber": 3}
```

400, `application/problem+json`

```json
{
  "detail": "The request is not valid.",
  "status": 400,
  "title": "Bad Request",
  "code": "VALIDATION_FAILED",
  "errors": [
    {"field": "kcal", "message": "must not be negative"},
    {"field": "fat", "message": "is required"},
    {"field": "fiber", "message": "is not a known field"}
  ]
}
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`, output above. The 136 existing tests ran and their files are unchanged. |
| 2 | pass | `createsAndReadsProductWithDocumentedJson`, `writesPlainNumbersAndNulls`, `replacesAllValues`, `returnsDocumentedCandidate`. They compare the exact response text, so 63.00 or a missing null would fail. |
| 3 | pass | `convertsPerServingLabel` reads 380.00 from the database |
| 4 | pass | `LabelRulesTests`, tests named `limits…` and `rejectsNegativeValuesAfterRounding`, for `G` and `ML` where the rule depends on the basis |
| 5 | pass | `warnsAboutImplausibleEnergy`, first seven cases. The others cover the edges of both tolerances and of the kJ range. |
| 6 | pass | `findsProduct`, `findsNothingForUnrelatedQuery` |
| 7 | pass | `ordersByExactNameThenSimilarityThenLastLoggedThenName`, `ordersWithoutQueryByLastLoggedThenName`, `limitsNumberOfResults`, `treatsWildcardsAsOrdinaryCharacters` |
| 8 | pass | tests under "Errors" and "Duplicates" in `ProductRestTests`. `INTERNAL_ERROR` is covered in `LogHygieneTests`. |
| 9 | pass | `storesOneOfTwoSimultaneousProducts`, 20 pairs started together |
| 10 | pass | `LogHygieneTests`. As a counter-check I removed the settings: without `logServerErrorDetail=false`, and with the two loggers back on, a test fails. |
| 11 | pass | In Compose: a duplicate through REST, plus a check violation and a duplicate through `psql`. `docker compose logs` contains the three errors with their constraint names and no product name or brand. |
| 12 | pass | the `grep` finds nothing |

The search setting does not leak: `searchDoesNotChangeThresholdOfPooledConnections` checks the pool after each of 30 searches.

## Deviations

Beyond the wording of the task:

- **`log_min_error_statement=panic` in Compose.** `terse` removes the row data, but PostgreSQL also logs the text of a failed statement. A statement typed into `psql` contains the name, so criterion 11 needs this second setting.
- **Two log levels in `application.yaml`.** Tomcat logs the whole request line of a malformed request, including the search query. Hibernate logs the text of database errors, which can quote a value.
- **Unexpected errors are logged without their message,** only with class names, SQL states and stack frames.
- **The search threshold is set to 0.4499999.** Measured: PostgreSQL does not match a similarity of exactly 0.45 with a threshold of 0.45, but the contract says "reaches 0.45". `findsProductWithExactlyTheMinimumSimilarity` covers it.

Where the documents leave a detail open:

- **Candidates of a duplicate** have the same fields as search results, including `lastLoggedAt` and `lastAmount`.
- **The newest entry** is the one with the latest `eaten_at`, which is also `lastLoggedAt`.
- **Upper limits of fibre (99999.99) and serving size (999999.99)** are those of the columns. Larger values would otherwise be a 500.
- **A tiny negative value** such as -0.004 rounds to 0 and is accepted, because limits are checked after rounding.
- **JSON is read strictly.** Numbers sent as text (`"63"`) and duplicate field names are rejected.
- **Trimming also removes non-breaking spaces.** Text with a null character or half a surrogate pair is rejected, because PostgreSQL cannot store it.
- **An empty `query` parameter** is an error. Only a missing one lists recent products.
- **An invalid UUID in the path** is `VALIDATION_FAILED` with field `id`. Validation of a `PUT` body comes before the check that the product exists.
- **Other client errors** without a code of their own become `VALIDATION_FAILED` with status 400.

## Open problems

- **Requests that are not valid HTTP** get Tomcat's plain HTML page with status 400, for example an unescaped `{` in the URL. Tomcat rejects them before the application sees them. The page contains no input and no version. Browsers and HTTP libraries normally escape such characters.
- **Query parameters:** if `limit` is not a number, only that error is reported, even if `query` is invalid too. All errors in a JSON body are reported together.
- **`ApiExceptionHandler` needs `UNAUTHORIZED`, `FORBIDDEN` and `RATE_LIMITED`** in milestone 3. Until then a 401 or 403 from a filter would be reported as `VALIDATION_FAILED`.
- **MCP in milestone 3:** `JsonFields` only covers REST. Unknown fields and numbers in tool calls are read by Spring AI, so check there that unknown fields are rejected and numbers stay exact.

Cleanup: the stack, its volume, the generated `.env` and a temporary PostgreSQL container were removed. The image `sammich-app` remains in the local Docker cache.
