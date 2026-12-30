# Report 010: MCP server

Result: done. All seven tools work with a real MCP client and with the MCP Inspector. Two existing test classes outside of the named exception had to change (deviation 1).

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `mcp/McpTool.java` | interface of a tool: definition and call |
| `mcp/InputSchema.java`, `mcp/Hints.java` | input schemas and hints |
| `mcp/ToolCalls.java` | runs a tool, turns results and exceptions into one text content |
| `mcp/ProtocolJson.java` | reads and writes protocol messages with exact numbers |
| `mcp/SafeTransport.java` | unreadable parameters of a tool call give a protocol error instead of 500 |
| `mcp/McpConfiguration.java` | connects the tools and the credential to Spring AI, REST error format for rejected requests |
| `product/SaveProductTool.java`, `product/SearchProductsTool.java` | tools |
| `meal/LogMealTool.java`, `meal/GetDayTool.java`, `meal/UpdateEntryTool.java`, `meal/DeleteEntryTool.java` | tools |
| `targets/SetTargetsTool.java` | tool |
| `targets/TargetService.java` | `change`, which keeps omitted values, and `validateChange` |
| `product/ProductService.java` | `validateSearch`, so that all errors of a search come together |
| `common/JsonFields.java` | reads arguments that are already parsed, and whole numbers |
| `common/ExceptionDescription.java`, `common/ApiExceptionHandler.java` | the log text of unexpected errors, moved so that tools use it too |
| `*/*Controller.java` | reading of fields split off, so that REST and MCP share it. No change in behaviour. |
| `meal/*Service.java`, `targets/TargetsInput.java` | comments |

Other files: `backend/pom.xml` (BOM and starter), `application.yaml` (MCP server, two loggers off).

Tests, below `backend/src/test/`:

| File | Content |
|---|---|
| `java/sammich/mcp/McpTests.java` | base: a real MCP client with a token, REST with a session |
| `java/sammich/mcp/ToolListTests.java`, `resources/mcp-tools.json` | server information, reviewed tool list |
| `java/sammich/mcp/ToolResultTests.java`, `ToolInputTests.java`, `ToolErrorTests.java`, `SetTargetsTests.java` | results, invalid input, error codes, targets |
| `java/sammich/mcp/McpProtocolTests.java`, `McpLogHygieneTests.java` | credentials, raw requests, logs |
| `java/sammich/auth/RouterMappings.java`, `PermissionTests.java` | router functions in the mapping test |
| `java/sammich/auth/TestTokens.java`, `RestTests.java` | tokens for tests in other packages |
| `java/sammich/auth/OriginTests.java`, `ProxyTests.java` | expected answer of the existing endpoint |

## How it works

1. The security filters check token, kind, `Origin` and size as before.
2. The router function for `/mcp` rejects other methods and media types. It turns every error of the transport into the REST format.
3. The transport of Spring AI reads the message with `ProtocolJson`. Decimals become `BigDecimal` while parsing, so no binary fraction ever exists. The mapper is set in the transport and in the server, because the SDK converts the parameters a second time.
4. The credential is taken from the request into the context of the call, so it does not depend on the thread.
5. The SDK's own schema check is off. It has other messages and logs values.
6. `ToolCalls` passes the arguments to the tool as `JsonFields`. The tool reads them with the same code as REST, reports all errors together, and calls the service.
7. The result is written with the mapper of the REST controllers. Every exception is caught here, because the SDK would send its message to the client.

## Tool texts

**Server instructions**

> Sammich is the user's own nutrition tracker. It stores food products with the values of their labels, logs meals, and compares each day with the user's targets. The server converts and calculates all values, so label values and amounts are passed on as they are. Energy is always kcal, not kJ. Products are found with search_products before they are saved or logged; when several candidates fit, the user decides. Food without a fitting product can be logged as an estimate, and the user should know that it is one. Results contain the remaining values of the day and warnings that are meant for the user.

**`delete_entry`** (Delete entry)

> Deletes one logged entry permanently. Other entries of the same meal stay.
>
> The result contains the deleted entry, so that it can be logged again, and the summary of its day with the values consumed and remaining for the user.

**`get_day`** (Get day)

> Returns everything logged on a day, with the ID of each entry, and the totals of the day.
>
> For kcal, protein, carbs and fat it contains the consumed value, the target, what remains and the percentage reached. A negative remaining value means that the target is exceeded. Values of a target that is not set are null. estimatedCount is the number of entries with estimated values.

**`log_meal`** (Log meal)

> Logs a meal with one or more items. Either all items are stored or none.
>
> An item is a saved product with the amount eaten, in g or ml or in servings. The server calculates its values. Products are identified by ID, which search_products finds; when several candidates fit, the user decides. For food without a fitting product, an item can be an estimate with a description and the total values. Estimates are marked as such, and the user should know that the values are estimated.
>
> The result contains the logged entries and the summary of the day with the values consumed and remaining for the user. replayed is true if the idempotency key was already used for the same meal, so nothing new was stored. possibleDuplicateOf is set if the same meal was already logged within the last 10 minutes. The new one is stored anyway, and the user can say whether it was meant twice.

**`save_product`** (Save product)

> Saves a food product with the nutrition values of its label, or replaces all values of an existing one.
>
> The values are passed on as they are on the label, together with the amount they refer to in valuesPer. The server converts them to values per 100 g or 100 ml. The energy value is kcal, not kJ.
>
> Without productId a new product is created; search_products shows whether it already exists. With productId all values of that product are replaced, and omitted optional values are removed. Meals that were already logged do not change.
>
> The result has the status SAVED with the product, or DUPLICATE if another product already has this name and brand. Then nothing was stored, and candidates contains the existing product. warnings are meant for the user: they say that the saved values look wrong, for example because kJ was read as kcal.

**`search_products`** (Search products)

> Finds saved products by name or brand, with their ID, values per 100 g or 100 ml, serving size, and when and in which amount they were last logged. Without a query it returns the most recently logged products.
>
> This is how a product is found before it is logged with log_meal, and before a new one is saved with save_product. The best match comes first. When several candidates fit, the user decides which one is meant.

**`set_targets`** (Set targets)

> Changes the daily targets from today on. Past days keep their targets.
>
> Omitted values stay as they are, and at least one must be given. A target cannot be removed with this tool.
>
> The result contains all targets that apply now, and the summary of today with the values consumed and remaining for the user.

**`update_entry`** (Update entry)

> Corrects one logged entry. Omitted fields stay as they are, and at least one must be given besides entryId.
>
> For an entry with a product, amount changes how much was eaten, and the server recalculates the values from those the product had when the entry was logged. For an estimate, estimate replaces the description and all values. eatenAt works for both.
>
> The result contains the changed entry and the summary of the day it belongs to now, with the values consumed and remaining for the user.

The texts of the fields are in `backend/src/test/resources/mcp-tools.json`.

## Test output

```text
[INFO] Tests run: 904, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  43.705 s
```

776 existing tests and 128 new ones: 126 in `sammich.mcp`, 2 in `PermissionTests`.

## Raw answers

From the Compose stack, with a valid token. Every answer took less than 0.05 seconds.

| Request | Status | Body |
|---|---|---|
| unknown method | 200 | `{"jsonrpc":"2.0","id":1,"error":{"code":-32601,"message":"Method not found: example/unknown"}}` |
| `server/discover` with `MCP-Protocol-Version: 2026-07-28` | 200 | `{"jsonrpc":"2.0","id":1,"error":{"code":-32601,"message":"Method not found: server/discover"}}` |
| unknown tool | 200 | `{"jsonrpc":"2.0","id":1,"error":{"code":-32602,"message":"Unknown tool: invalid_tool_name","data":"Tool not found: example_tool"}}` |
| malformed JSON | 400 | `{"detail":"The request is not valid.","status":400,"title":"Bad Request","code":"VALIDATION_FAILED","errors":[{"field":null,"message":"The request is not valid."}]}` |
| empty body | 400 | the same |
| `GET`, `DELETE` | 405, `Allow: POST` | `{"detail":"This path does not support the method.","status":405,"title":"Method Not Allowed","code":"REQUEST_NOT_SUPPORTED"}` |

The text "invalid_tool_name" is a fixed text of the SDK.

## Size and memory

arm64, no container limit.

| | Before | After |
|---|---|---|
| Image, `docker images` | 608 MB | 628 MB |
| Image, `docker image inspect` | 169.5 MB | 179.2 MB |
| App container about 5 seconds after it was healthy | not measured, 411 MiB in `STATUS.md` for the empty application | 444 MiB |

After the requests of this report: 447 MiB. The database used 49 MiB.

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass with a deviation | `./mvnw verify`. Besides `PermissionTests`, one expectation each in `OriginTests` and `ProxyTests` changed, see deviation 1. |
| 2 | pass | `McpTests.connect`, `ToolListTests`, `ToolResultTests`, with the client of the MCP Java SDK |
| 3 | pass | `ToolListTests.toolListIsTheReviewedOne` |
| 4 | pass | `ToolResultTests.*GivesSameResultAsRest`. Most compare the complete text, with IDs replaced by their order where they differ. |
| 5 | pass | `ToolResultTests.amountsArriveWithAllDigits`. The search, with and without word boundaries, finds nothing. |
| 6 | pass | `ToolInputTests`, 37 cases. `get_day`, `search_products` and `set_targets` have no required field. For `set_targets`, the rule about at least one value is tested instead. |
| 7 | pass | `ToolErrorTests`: `VALIDATION_FAILED`, `NOT_FOUND`, `IDEMPOTENCY_CONFLICT`, `INTERNAL_ERROR` |
| 8 | pass | `ToolResultTests` |
| 9 | pass | `SetTargetsTests`. With an update that ignores the stored row, in a copy, the simultaneous test failed. |
| 10 | pass | `McpProtocolTests`, `ToolResultTests.logMealStoresIdOfToken` |
| 11 | pass | `McpProtocolTests`, and by hand as listed above |
| 12 | pass | `PermissionTests.everyMappingNeedsCredentialUnlessListed`, `unprotectedRouterFunctionIsNoticed`, `unknownConditionOfRouterFunctionIsNoticed` |
| 13 | pass | `McpLogHygieneTests`. With the two loggers on, in a copy, the test with malformed requests failed. |
| 14 | pass | Inspector 2.21.0 listed the seven tools and logged an estimate. `GET /summary/today` then showed 105 kcal and one entry. No meal data or token was in the log. The stack, its volume and `.env` were removed. |

## Deviations

1. **`OriginTests` and `ProxyTests` changed**, although criterion 1 allows only `PermissionTests`. Both expected 404 for an allowed request to `/mcp`, because the endpoint did not exist yet. Now they expect 406, since their requests lack the `Accept` header of the protocol. All cases of forbidden origins are unchanged. `RestTests` got a getter for the test password.
2. **Rejected requests to `/mcp` get the REST format**, as the architecture demands, also for malformed messages. The transport of Spring AI would answer with a serialised exception. A readable message with an unknown method, an unknown tool or unreadable parameters gets an error of the protocol with status 200.
3. **An unknown tool is an error of the protocol**, not a tool result. The MCP specification provides for this, and the architecture does not mention the case.
4. **`Accept` must name `application/json` and `text/event-stream`**, otherwise the answer is 406. The specification demands both. `*/*` is not enough; the transport itself would reject it with 400. Another `Content-Type` than JSON gives 415, as for REST.
5. **A field sent twice makes the whole message invalid** (400), so there is no tool result with a path. REST answers the same.
6. **The loggers of the MCP SDK and of the transport are off.** They write messages, tool names and client names. Unexpected errors are still logged without content by `ToolCalls` and `ApiExceptionHandler`. For problems inside the SDK, there is only the status.
7. **The title is sent twice**, as `title` and in the annotations, because older clients read only the second.
8. **`idempotentHint` is false for the tools whose row in the architecture does not list it.** It has no meaning for read-only tools.
9. **`additionalProperties: false`, limits and formats in the schemas are only information.** The services decide. An omitted optional field may also be sent as null, as for REST.
10. The tools are listed by name, not in the order of the architecture document.

## Open problems

- **Claude's own client is not tested.** Task 011 should check that it sends both media types in `Accept`, whether it sends `Origin`, and that it falls back to `initialize` after the answer to `server/discover`. That answer has status 200 with code -32601.
- **`MCP-Protocol-Version` is not checked.** The SDK ignores the header, although the specification asks for 400 for unsupported versions. Rejecting it could break the fallback of newer clients.
- **Claude may convert numbers itself.** Digits are exact from the request on. What happens before that is outside of the server.
- **Schema checks on the client side:** if a client validates against the schema, it may refuse null for an optional field before the server sees it.
- **Spring AI is new code in the path of every request.** `SafeTransport` and the router function work around behaviour of version 2.1.1 with MCP SDK 2.2.1. The tests notice if an update changes it.
