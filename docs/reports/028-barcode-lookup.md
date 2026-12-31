# Report 028: Look up a barcode in Open Food Facts

`lookup_barcode` suggests the values of a product and saves nothing. All 11 criteria pass.

| # | Criterion | Result |
|---|---|---|
| 1 | Every status, choice of the set, basis, missing fields, kJ, serving; `FOUND` saved unchanged, per 100 g and per serving | pass |
| 2 | Barcodes with 8, 12, 13 and 14 digits; everything else without a request | pass |
| 3 | Broken and hostile answers: no `INTERNAL_ERROR`, below 8 seconds | pass |
| 4 | A redirect is not followed | pass |
| 5 | 10 lookups per minute, and a pause after 429 and 503 | pass |
| 6 | `get_day` answers during 8 slow lookups | pass |
| 7 | Complete request checked | pass |
| 8 | Log with and without an error, with `INFO` and `DEBUG` | pass, in a new class, not in `McpLogHygieneTests` |
| 9 | Ten tools, only this one with `openWorldHint` | pass. Only `ToolListTests` and its file changed. |
| 10 | Real check, 13 requests with pauses | pass, see below |
| 11 | `./mvnw verify` | pass, 1463 tests, 0 failures, 0 skipped. Run with `-DforkCount=3`, which only runs the classes in parallel. |

**Real barcodes:** 3017620422003 (food) `FOUND`, G. 5449000000996 (drink) `FOUND`, ML. 0729927750934 (missing values) `INCOMPLETE`, ML. 7391846205135 (unknown) `NOT_FOUND`. 40084107 (8 digits) `FOUND`, G. Of the 13 requests, 2 were sent with `curl` to see the format, and 1 was a search for a product without values. The other 10 used the client.

**Deviations, where the contract is silent**

- A value with another unit than expected (such as mg), or with too many digits, counts as missing. So does a serving size of 0 or less.
- Halves of surrogate pairs are removed from texts too, because `save_product` refuses them.
- Without a usable set, `valuesPer` is null, and the basis comes from the package or serving, without `UNIT_UNCLEAR`.
- A 404 without `product_not_found` is `UNAVAILABLE`.

**Open problems**

- Made-up barcodes often have an entry: 9999999999994, 9780201379624 and 5901234123457 were all `FOUND`. One had 0 for every value and no warning. Only the comparison with the package helps.
- The app's memory and the lookup in the image were not measured. The overseer does that.
