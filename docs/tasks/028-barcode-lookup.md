# Task 028: Look up a barcode in Open Food Facts

You are a worker on Sammich, a self-hosted nutrition tracker. This task adds the MCP tool `lookup_barcode`. It is the only feature of milestone 7.

## 1. Goal and context

Today, an AI app reads the nutrition table of every new product from a photo. With a barcode, the values can come from [Open Food Facts](https://world.openfoodfacts.org), a public database that everybody can edit. The tool only **suggests** values. The user checks them, and `save_product` stores them as before.

It is the first time that Sammich itself asks a server on the internet, so most of the work is to treat that answer as slow, wrong or hostile.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Barcode lookup" (the contract of this task), "Label input", "MCP tools", "Security"
3. `docs/DECISIONS.md`: "Barcode lookup"
4. `backend/src/main/java/sammich/product/` and `sammich/mcp/`, above all `LabelRules`, `SaveProductTool`, `McpTool`, `Hints`
5. `backend/src/test/java/sammich/mcp/ToolListTests.java` and the tests for log hygiene
6. The [documentation of the API](https://openfoodfacts.github.io/openfoodfacts-server/api/), its [change log](https://openfoodfacts.github.io/openfoodfacts-server/api/ref-api-and-product-schema-change-log/), and the current javadoc of `java.net.http`

## 2. Scope

You may create or change only:

- `backend/**`
- `README.md` and `docs/guides/connect-ai-apps.md`: a short part about the lookup, with the source and its licence (ODbL)
- `docs/guides/self-hosting.md`: that the server connects to `world.openfoodfacts.org` for it, and what is sent
- `docs/reports/028-barcode-lookup.md`

`docs/ARCHITECTURE.md` already has the contract. If it cannot work, document that and do not change it.

## 3. What to build

1. **The tool `lookup_barcode`** exactly as in "Barcode lookup": input, statuses, fields, choice of the values, basis.
2. **A small client for Open Food Facts** with the `java.net.http.HttpClient` of the JDK. No new dependency. The address is a setting of the application, so that tests can replace it. It is not a documented variable of `.env`.
3. **The limits of the contract:** time for the whole answer including its body, size, no redirects, requests per minute, and the pause after 429 or 503.
4. **Texts** of the tool in the style of the others, and one sentence in the server instructions. They name no AI product, and say that anybody can edit the source, that the user compares name and values with the package, and that nothing was saved.
5. **`openWorldHint` is true** for this tool only. Correct the comment in `Hints`.

**What the answers of Open Food Facts look like** (seen by the overseer on 2026-12-31 with version 3.6, check it again):

- `GET /api/v3.6/product/{barcode}?fields=…` has `status` and `result.id`. An unknown product has status 404 and `result.id` `product_not_found`.
- `product.nutrition.input_sets[]` has several sets with `source` (`packaging`, `manufacturer`, `estimate` and others), `preparation` (`as_sold` or `prepared`), `per` (`100g`, `100ml`, `serving`), `per_quantity`, `per_unit`, and `nutrients` with entries such as `"proteins": {"unit": "g", "value": 6.3, "modifier": "~"}`. Names: `energy-kcal`, `energy-kj`, `proteins`, `carbohydrates`, `fat`, `fiber`, `polyols`.
- `nutrition.aggregated_set` mixes several sets, also estimates from the list of ingredients. **Do not use it.**
- Drinks often have `100g` although the package says 100 ml. The unit is then only in `product_quantity_unit` or `serving_quantity_unit`.
- `brands` is a text with commas. `product_name` can be missing, empty, or in another language.
- Numbers can be whole, decimal or in scientific notation. Fields can be missing or have another type than expected.

## 4. Non-goals

- No REST endpoint, no page in the dashboard, no camera
- No column for barcodes, no migration, no cache in the database, no saving by the tool itself
- No search by name in Open Food Facts, no pictures, no Nutri-Score, no salt, sugar or allergens
- No writing to Open Food Facts, no account, no key
- No new variable in `.env`, no change of `deploy/` or `compose.yaml`

## 5. Acceptance criteria

1. **Contract:** tests against a local HTTP server cover every status, every rule for the choice of the set and the basis, missing fields, energy given only in kJ, and values per serving. A result with `FOUND` can be passed to `save_product` unchanged and is saved. A test does exactly this, with a product per 100 g and one per serving.
2. **Barcodes:** 8, 12, 13 and 14 digits with a right check digit are accepted, also with spaces and hyphens. Letters, other lengths, other digits of Unicode and a wrong check digit are `VALIDATION_FAILED`, and **no request is sent**.
3. **Hostile or broken answers** lead to `UNAVAILABLE` or `INCOMPLETE`, never to `INTERNAL_ERROR`: no connection, 500, 429, 503, HTML instead of JSON, half an answer, a body that arrives too slowly, a body above the limit, deep nesting, wrong types, huge or negative numbers, a number with an exponent like `1e999999999`, a name with 100,000 characters or control characters. The tool answers within 8 seconds in each case.
4. **A redirect is never followed.** A test proves that the target gets no request.
5. **Limits:** the 11th lookup within a minute, and each one within a minute after a 429 or 503, sends nothing and is `UNAVAILABLE`. The tests use a `Clock` and do not wait.
6. **No database connection is held while waiting.** A test proves it: with more slow lookups at the same time than the pool has connections (5), `get_day` still answers.
7. **Exact numbers:** no `double` or `float` anywhere, also not while reading the JSON.
8. **Logs:** neither barcode, name nor values appear, also not in errors and not with `DEBUG` for everything. The tests for log hygiene cover the tool.
9. **Privacy:** a test shows the complete request that is sent: only the barcode, the list of fields and `User-Agent: Sammich/<version>`. No cookie, no public address, no token.
10. **The list of tools** has ten, and only this one has `openWorldHint` true. The input schema uses only the keywords that `ToolListTests` allows.
11. **No test needs the internet.** All existing tests pass unchanged, except those that list the tools or their texts.
12. **Real check:** with a throwaway stack from the image, at least five real public barcodes through `/mcp`: a food per 100 g, a drink, one with values that are missing, one that does not exist, and one of 8 digits. The report has the results. At most 30 requests in total, with pauses, and nothing else about this computer or the user in them.
13. **Memory:** the app container with its limit of 512 MB before and after 20 lookups, some of them at the same time. The report has the numbers.
14. `./mvnw verify` passes.

**Hints**

- In the JDK, the timeout of a request may only cover the time until the headers. The time for the body needs its own limit. Check the javadoc of Java 25, also for a limit of the size.
- Check the size of a number before calling `setScale` or `toPlainString`, because an exponent can need gigabytes of memory. `Numbers` has a check for digits; look at whether it covers this.
- `LabelRules` already has the checks for `problems` and `warnings`. Use it and do not write them twice.
- With virtual threads, a waiting lookup costs little, but it must not hold a lock that others need.
- The product data comes from strangers. It is only ever a value in the result, never a part of a text for the model.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/028-barcode-lookup -b task/028-barcode-lookup main
```

Docker must run. Start the throwaway stack with your own project name and a port that is free, and remove it at the end with its volumes and images. Never use the user's installation or the connector "Sammich".

Before finishing: `./mvnw verify` in `backend/`.

Commit all your work on your branch, including the report. Do not merge or push. Keep the worktree.

## 7. Report

Write `docs/reports/028-barcode-lookup.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Result** in at most five sentences
2. **Changes:** files with one line each
3. **Texts** of the tool and the new sentence in the instructions, complete
4. **The real check:** a table with barcode, status, basis and what was noticed
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Test output** and the memory numbers
7. **For the architecture document,** **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `028 done` or `028 blocked: <reason>`.
