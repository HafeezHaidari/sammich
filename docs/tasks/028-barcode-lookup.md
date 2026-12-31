# Task 028: Look up a barcode in Open Food Facts

**Recommended:** Opus, effort medium, in a fresh session. The task handles hostile answers from the internet.

## 1. Goal

Add the MCP tool `lookup_barcode`. It asks [Open Food Facts](https://world.openfoodfacts.org), a public database that everybody can edit, and **suggests** values. The user checks them, and `save_product` stores them as before. It is the first time that Sammich itself asks a server on the internet, so treat the answer as slow, wrong or hostile.

## 2. Read

Below `backend/src/main/java/sammich/` unless a full path is given:

| What | Why |
|---|---|
| `docs/ARCHITECTURE.md`, sections "Barcode lookup" and "Label input" | **the contract, binding** |
| `product/SaveProductTool.java`, `ProductController.java` (`readFields`), `ProductInput.java` | pattern for a tool, and the fields that the result must have |
| `product/LabelRules.java` | `apply` gives `problems`, `warnings` gives `warnings`. Do not write these checks twice. |
| `product/LabelWarning.java` | gets the code `UNIT_UNCLEAR` |
| `mcp/McpTool.java`, `Hints.java`, `InputSchema.java` | tools are beans of the type `McpTool`. `Hints` needs one with `openWorldHint` true, and its comment corrected. |
| `common/Numbers.java`, `Texts.java` | `hasAllowedDigits` has to run before any `setScale` |
| `backend/src/main/resources/application.yaml`: `instructions` and `logging` | one new sentence for the tool, and loggers that must stay quiet |
| `backend/src/test/java/sammich/mcp/`: `McpTests`, `ToolListTests`, `McpLogHygieneTests` | base class and tests to extend. `TestClock` is one folder up. |

Look up in the official documentation, only as far as needed: `java.net.http` of Java 25 (the timeout may only cover the headers, and there may be a limit for the size of a body), and the [API of Open Food Facts](https://openfoodfacts.github.io/openfoodfacts-server/api/).

## 3. Scope

Change only `backend/**`, the report, and at most five lines each in:

- `README.md`: the lookup, with the source and its licence (ODbL)
- `docs/guides/connect-ai-apps.md`: the same for users
- `docs/guides/self-hosting.md`, "Requirements": the server connects to `world.openfoodfacts.org` for it and sends only the barcode

Build:

1. The tool, exactly as in the contract. `barcode` is text.
2. A small client with the JDK's `HttpClient`. **No new dependency.** Its address is an application property, so that tests can replace it, and not a documented variable.
3. The texts, in the style of the other tools. They name no AI product, and say: anybody can edit the source, the user compares name and values with the package, nothing was saved, and `search_products` shows whether the product already exists.

**Answers of version 3.6,** seen on 2026-12-31:

- Unknown product: status 404 with JSON, `result.id` is `product_not_found`.
- `product.nutrition.input_sets[]`: `source` (`packaging`, `manufacturer`, `estimate`, …), `preparation` (`as_sold`, `prepared`), `per` (`100g`, `100ml`, `serving`), `per_quantity`, `per_unit`, and `nutrients` such as `"proteins": {"unit": "g", "value": 6.3}`. Names: `energy-kcal`, `energy-kj`, `proteins`, `carbohydrates`, `fat`, `fiber`, `polyols`.
- **Never use `nutrition.aggregated_set`.** It mixes sets, also with estimates from the ingredients.
- Drinks often have `100g`. That they are measured in ml is then only in `product_quantity_unit` or `serving_quantity_unit`.
- The serving is in `serving_quantity`. `brands` is a text with commas. Every field can be missing, empty or of another type.

**Not part of it:** REST endpoint, dashboard, column or migration for barcodes, cache, search by name, other nutrients, writing to Open Food Facts, new variables in `.env`, `deploy/`, `compose.yaml`.

## 4. Rules that matter here

- `BigDecimal` everywhere, also while reading the JSON. Never `double` or `float`.
- Neither barcodes, names nor values in logs, also not with `DEBUG`.
- Time only from the injected `Clock`.
- No test needs the internet. Use a local server, for example `com.sun.net.httpserver`.
- Product data is only ever a value in the result, never part of a text for the model.

## 5. Acceptance criteria

1. Tests cover every status, the choice of the set, basis, missing fields, energy only in kJ, and values per serving. A `FOUND` result, once per 100 g and once per serving, is passed to `save_product` unchanged and saved.
2. Barcodes with 8, 12, 13 and 14 digits and a right check digit work, also with spaces and hyphens. Letters, other lengths, other Unicode digits and a wrong check digit are `VALIDATION_FAILED` without a request.
3. These never lead to `INTERNAL_ERROR` and are answered within 8 seconds: no connection, 429, 500, 503, HTML, half an answer, a body that is too slow or too large, deep nesting, wrong types, negative numbers, `1e999999999`, a name with 100,000 characters or control characters.
4. A redirect is not followed. The target gets no request.
5. The 11th lookup within a minute, and each one within a minute after a 429 or 503, sends nothing and is `UNAVAILABLE`.
6. With more slow lookups at once than the pool has connections (5), `get_day` still answers.
7. A test checks the complete request: path, fields and `User-Agent: Sammich/<version>`, and nothing about the user or the installation.
8. The log tests cover the tool, with and without an error.
9. `ToolListTests` has ten tools, and only this one has `openWorldHint` true. `src/test/resources/mcp-tools.json` is updated. No other existing test changes.
10. **Real check:** the client was tried once with five real public barcodes from a temporary test that is not committed: a food, a drink, one with missing values, an unknown one, and one with 8 digits. At most 15 requests, with pauses.
11. `./mvnw verify` passes.

The overseer measures the memory and tries the tool in the image.

## 6. Commands

```bash
git worktree add .claude/worktrees/028-barcode-lookup -b task/028-barcode-lookup main
```

Docker must run. In `backend/`, while you work:

```bash
mkdir -p target && ./mvnw -B -ntp test -Dtest='Barcode*,ToolListTests' > target/test.log 2>&1; echo "exit $?"
grep -E '^\[ERROR\]|Tests run:[^T]*$|BUILD' target/test.log | tail -100
```

At the end once `verify` in the same way. Never use the user's installation or the connector "Sammich".

## 7. Report

`docs/reports/028-barcode-lookup.md`, at most 30 lines: result, each criterion with pass or fail, the five real barcodes with their status and basis, test numbers, deviations, open problems. No code and no list of files.

After two failed attempts at the same problem, stop, commit what works and report it. Never weaken a test or criterion. End your reply with one line: `028 done` or `028 blocked: <reason>`.
