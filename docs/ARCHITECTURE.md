# Architecture

The contracts in this file are binding. Changes need an entry in `DECISIONS.md`.

## Components

```text
Any AI app ──────── MCP over HTTPS ──┐
iOS Shortcuts ───── REST ────────────┤
Android HTTP Shortcuts ── REST ──────┼──► Spring Boot ──► PostgreSQL
iOS widget ──────── REST, read-only ─┤    MCP + REST       not published
PWA dashboard ───── REST, session ───┘    + static files
                                              │
                                              └──► Open Food Facts, only for lookup_barcode
```

- MCP tools and REST controllers are thin adapters over the same services.
- The backend does all nutrition math and never calls an LLM.
- Spring Boot serves the dashboard's static files on the same origin.
- Widgets only display values. Remaining amounts and percentages come from the backend.

## Data model

IDs are UUIDs. Timestamps are `timestamptz`. Nutrition values and amounts are `numeric`, mapped to `BigDecimal`.

### People

**Task 030, not built yet.** An installation has one or more people. Each has an own diary. What belongs to whom:

| Personal | Shared by all |
|---|---|
| meals, entries, targets, tokens, sessions, connected apps, when and how much of a product was last logged | products, timezone |

- **Table `person`:** `id` uuid, `name` text (1 to 50 characters, not blank, unique without regard to upper and lower case), `password_hash` text, null, `owner` boolean, `created_at`. Exactly one person is the owner. Only the owner has no `password_hash`, because that password is `SAMMICH_OWNER_PASSWORD`.
- **`V4`** creates the owner with the name "Owner" and gives them all existing rows.
- **`person_id`**, never null, is in `access_token`, `meal_log`, `meal_entry`, `targets` and `oauth_code`. Foreign keys over both columns make sure that a meal has the person of its token, and an entry the person of its meal.
- **Unique per person:** `idempotency_key`, and `effective_from` of the targets. Possible duplicates are only looked for in the own meals.
- **The person always comes from the credential,** never from a field, a path or a header.
- **What belongs to somebody else does not exist:** `NOT_FOUND`, and nothing tells the difference.

### `product`

| Column | Type | Rule |
|---|---|---|
| `id` | uuid | primary key |
| `name` | text | 1 to 200 characters |
| `brand` | text, null | up to 200 characters |
| `basis` | text | `G` or `ML` |
| `kcal`, `protein`, `carbs`, `fat` | numeric(7,2) | per 100 g or 100 ml, ≥ 0 |
| `fibre`, `polyols` | numeric(7,2), null | per 100, ≥ 0 |
| `serving_size` | numeric(8,2), null | in g or ml, > 0 |
| `created_at`, `updated_at` | timestamptz | |

Unique on lower-case name plus lower-case brand, with a missing brand treated as empty. Search uses a trigram index (`pg_trgm`) on `lower(name || ' ' || coalesce(brand, ''))`; queries must use the same expression. See "Products" under "REST API" for the matching rules.

Names and brands are trimmed before saving, and an empty brand is stored as null.

### `meal_log`

One row per log call. It stays when its entries are deleted.

| Column | Type | Rule |
|---|---|---|
| `id` | uuid | primary key |
| `idempotency_key` | text, null | unique, 8 to 100 characters |
| `request_hash` | text | SHA-256 of the normalised items and `eatenAt` |
| `access_token_id` | uuid, null | references `access_token` |
| `created_at` | timestamptz | |

### `meal_entry`

| Column | Type | Rule |
|---|---|---|
| `id` | uuid | primary key |
| `meal_log_id` | uuid | references `meal_log` |
| `product_id` | uuid, null | references `product` |
| `name` | text | 1 to 410 characters. Snapshot of product name and brand, written as `Name (Brand)`, or the estimate's description. |
| `estimated` | boolean | true when there is no product |
| `basis` | text, null | snapshot, null for estimates |
| `amount` | numeric(8,2), null | in g or ml, > 0, null for estimates |
| `kcal_per_100`, `protein_per_100`, `carbs_per_100`, `fat_per_100` | numeric(7,2), null | snapshot, null for estimates |
| `kcal`, `protein`, `carbs`, `fat` | numeric(9,2) | calculated totals, ≥ 0 |
| `eaten_at` | timestamptz | |
| `local_date` | date | day of `eaten_at` in the timezone configured when the entry was written. Indexed. |
| `created_at`, `updated_at` | timestamptz | |

A check constraint enforces that an entry is either complete with product, basis, amount and snapshot, or an estimate with none of them.

### `targets`

| Column | Type | Rule |
|---|---|---|
| `effective_from` | date | primary key |
| `kcal`, `protein`, `carbs`, `fat` | numeric(7,1), null | > 0 when set |

The targets for a day are the row with the latest `effective_from` on or before that day. A row with four null values removes all targets from that day on.

### `access_token`

| Column | Type | Rule |
|---|---|---|
| `id` | uuid | primary key |
| `kind` | text | `ASSISTANT`, `SHORTCUT`, `WIDGET` or `SESSION` |
| `label` | text | 1 to 100 characters, for example "iPhone widget" |
| `token_hash` | text | SHA-256, unique |
| `created_at` | timestamptz | |
| `last_used_at`, `expires_at`, `revoked_at` | timestamptz, null | |

Tokens are revoked, never deleted.

### `oauth_app`, `oauth_request`, `oauth_code`

Only for "Connecting AI apps". Requests and codes are removed together with their app.

| Table | Columns |
|---|---|
| `oauth_app` | `id`, `name` (null, 1 to 100 characters), `secret_hash` (null for apps without a secret), `redirect_uris` (1 to 10), `created_at`, `connected_at` (null until the first token) |
| `oauth_request` | `id`, `app_id`, `redirect_uri`, `state` (null), `code_challenge`, `resource`, `created_at`, `expires_at`. Deleted with the decision. |
| `oauth_code` | `code_hash`, `app_id`, `redirect_uri`, `code_challenge`, `resource`, `expires_at`, `access_token_id` (null until it is used) |

- A used code stays as long as its token is valid, because a second use revokes the token.
- **Whoever needs several of these rows locks the app first,** then its request or code. Removing expired or replaced rows skips those that are locked. Report 022 explains why this cannot end in a deadlock.

## Calculation rules

- **Entry total** = per-100 value × amount ÷ 100, rounded `HALF_UP` to 2 decimals and stored.
- **Serving** amount = number of servings × `serving_size`, rounded `HALF_UP` to 2 decimals. The number of servings itself is not rounded, so a third of a 150 g serving is 50 g. A product without a serving size rejects `SERVING`.
- **Day total** = sum of stored entry totals.
- **Output rounding** for entries and days: kcal to whole numbers, macros to 1 decimal, `HALF_UP`. Products are returned as stored, so replacing a product loses nothing.
- **JSON numbers** have no trailing zeros: 63, not 63.00.
- **Remaining** = target − rounded consumed value. It can be negative.
- **Percent** = rounded consumed value ÷ target × 100, rounded `HALF_UP` to a whole number. It can exceed 100.
- **Editing an amount** recalculates from the entry's snapshot, never from the current product. For `SERVING`, only the conversion to g or ml uses the product's current serving size.
- **`eatenAt`** defaults to now. It accepts an ISO 8601 date and time with an offset, or without one, which is then read in the configured timezone. In the hour skipped by a clock change, the time moves forward by one hour; in the repeated hour, the first one counts. More than 24 hours in the future and days before 2000-01-01 are rejected.

### Label input

Values may be given for any amount through `valuesPer` (default 100). The backend converts them to per 100, rounded to 2 decimals.

Rejected as `VALIDATION_FAILED`, after conversion:

- negative values, or polyols greater than carbs
- basis `G`: kcal above 950, or protein + carbs + fat above 105
- basis `ML`: kcal above 1100, or protein + carbs + fat above 150

Saved with a warning:

A warning has a `code` and a `message`.

- **`ENERGY_MISMATCH`:** EU labels count polyols as part of carbs, so:
  - `low` = 4 × protein + 4 × (carbs − polyols) + 9 × fat
  - `high` = `low` + 2 × fibre + 2.4 × polyols
  - tolerance = the larger of 20 kcal and 15% of the label's kcal
  - Warn when kcal is below `low` − tolerance or above `high` + tolerance.
  - Missing fibre and polyols count as 0. Alcohol is not modelled, so alcoholic drinks trigger this warning.
- **`POSSIBLE_KJ_VALUE`:** replaces `ENERGY_MISMATCH` when `high` > 0 and kcal ÷ `high` is between 3.6 and 4.8. The label's kJ value was probably read as kcal.

## Shared JSON

### Day summary

```json
{
  "date": "2026-12-29",
  "timezone": "Europe/Berlin",
  "updatedAt": "2026-12-29T18:42:00Z",
  "kcal": {"consumed": 1450, "target": 2200, "remaining": 750, "percent": 66},
  "protein": {"consumed": 98.5, "target": 150, "remaining": 51.5, "percent": 66},
  "carbs": {"consumed": 160, "target": null, "remaining": null, "percent": null},
  "fat": {"consumed": 48.2, "target": 70, "remaining": 21.8, "percent": 69},
  "targetsSet": true,
  "entryCount": 5,
  "estimatedCount": 1
}
```

- `targetsSet` is true if at least one target applies to that day.
- `target`, `remaining` and `percent` are null when that target is not set.
- `updatedAt` is the time the server calculated this response, in UTC and whole seconds.
- Clients compare `date` with the current day, so a cached response from yesterday is never shown as today.

### Day

The day summary plus `entries`, ordered by `eatenAt`, then by the time they were logged, then by their position in the log request.

### Entry

```json
{
  "id": "0b8f7c52-6f0e-4c43-9d55-0f6b5a0c9e11",
  "productId": "c0a4d6de-91a7-4f0b-8a44-5a3f6c1b7d20",
  "name": "Skyr Natur (Example Dairy)",
  "estimated": false,
  "amount": 250,
  "basis": "G",
  "kcal": 158,
  "protein": 27.5,
  "carbs": 10,
  "fat": 0.5,
  "eatenAt": "2026-12-29T07:15:00Z"
}
```

`productId`, `amount` and `basis` are null for estimates.

### Product

```json
{
  "id": "c0a4d6de-91a7-4f0b-8a44-5a3f6c1b7d20",
  "name": "Skyr Natur",
  "brand": "Example Dairy",
  "basis": "G",
  "per100": {"kcal": 63, "protein": 11, "carbs": 4, "fat": 0.2, "fibre": null, "polyols": null},
  "servingSize": 150
}
```

Search results also contain `lastLoggedAt` and `lastAmount`, both null if the product was never logged.

### Log request

```json
{
  "idempotencyKey": "5f0c2f0e-breakfast",
  "eatenAt": null,
  "items": [
    {"productId": "c0a4d6de-91a7-4f0b-8a44-5a3f6c1b7d20", "amount": 250, "unit": "BASE"},
    {"estimate": {"description": "Banana", "kcal": 105, "protein": 1.3, "carbs": 27, "fat": 0.4}}
  ]
}
```

- 1 to 30 items. Each has either `productId` with `amount`, or `estimate` with a description of 1 to 200 characters.
- `unit` is `BASE` (g or ml, default) or `SERVING`.
- The amount in g or ml, after converting servings, is rounded to 2 decimals and lies between 0.01 and 10,000.
- `unit` is not allowed for estimates.
- The values of an estimate are all required and rounded to 2 decimals: kcal from 0 to 10,000, macros from 0 to 1,000 g.
- `idempotencyKey` has 8 to 100 characters and is compared exactly.
- Errors name the item, for example `items[0].amount`. An unknown product is a `VALIDATION_FAILED` for `items[0].productId`, and a missing serving size one for `items[0].unit`.
- The whole call succeeds or nothing is stored.

### Log response

```json
{
  "mealLogId": "…",
  "replayed": false,
  "possibleDuplicateOf": null,
  "entries": [],
  "day": {}
}
```

- **Same content** means the same items in the same order and the same `eatenAt`, or none in both. Numbers are compared by value, so 250 equals 250.0. `request_hash` is calculated from this content without the key.
- **Same key, same content:** nothing new is stored. `replayed` is true and `entries` holds the original entries that still exist.
- **Same key, different content:** `IDEMPOTENCY_CONFLICT`.
- **Possible duplicate:** the meal is stored. `possibleDuplicateOf` holds the ID of the newest log call with the same content from the last 10 minutes that still has entries. It is null for a replay.
- Two simultaneous calls with the same key must store one meal.
- `day` is the summary of the day the meal was logged to: the day of `eatenAt`, or of the first call if `eatenAt` was missing. This also holds for a replay whose entries were moved or deleted.

## MCP tools

Endpoint `/mcp`, Streamable HTTP, `STATELESS` mode.

| Tool | Input | Output | Hints |
|---|---|---|---|
| `save_product` | `productId?`, `name`, `brand?`, `basis`, `kcal`, `protein`, `carbs`, `fat`, `fibre?`, `polyols?`, `valuesPer?`, `servingSize?` | `status`, `product`, `warnings[]`, `candidates[]` | destructive |
| `search_products` | `query?`, `limit?` (default 5, maximum 20) | `candidates[]` | read-only |
| `lookup_barcode` | `barcode` | see "Barcode lookup" | read-only, open world |
| `log_meal` | log request, key optional | log response | not destructive |
| `get_day` | `date?` (default today) | day | read-only |
| `update_entry` | `entryId`, and `amount?`, `unit?`, `eatenAt?`, `estimate?` | `entry`, `day` | destructive, idempotent |
| `delete_entry` | `entryId` | `deleted`, `day` | destructive |
| `get_targets` | none | `current`, `upcoming[]`, `history[]` | read-only |
| `suggest_targets` | see "Suggested targets" | see "Suggested targets" | read-only |
| `set_targets` | `kcal?`, `protein?`, `carbs?`, `fat?`, `effectiveFrom?` | `targets`, `warnings[]`, `day` | destructive, idempotent |

- **Results** are one text content with JSON. All documented fields are always present, with null or an empty list if there is no value.
- **`save_product`** creates without `productId` and replaces all values with it. If name and brand already exist, nothing is stored and `status` is `DUPLICATE` with `candidates`. Otherwise `status` is `SAVED`.
- **`update_entry`** accepts `estimate` only for estimates, and `amount` only for entries with a product. `day` is the summary of the entry's new day.
- **`search_products`** without `query` returns the most recently logged products.
- **`set_targets`** applies from `effectiveFrom`, default today. Omitted values are taken from the targets that apply on that day, and at least one must be given. `day` is the summary of today. Targets can be removed only through REST.
- **`day`** is a day summary everywhere except in `get_day`, which includes the entries.
- **Descriptions** of tools and fields, and the server instructions, say what a tool does and what its input means. They name no AI product, and cover these points without telling the model how to behave otherwise:
  - Products are found with `search_products` before saving or logging. When several candidates fit, the user decides.
  - Values are passed on as they are on the label, with `valuesPer`. The server calculates and converts everything.
  - The energy value is kcal, not kJ.
  - An estimate is for food without a fitting product, and the user should know that it is one.
  - `eatenAt` is omitted for a meal eaten now. A time without offset is read in the user's timezone.
  - Targets are suggested by `suggest_targets`. Missing inputs are asked for and never guessed, the described routine is matched to an activity level, and the suggestion is shown with its assumptions. `set_targets` follows only after the user has explicitly agreed.
  - Each meal gets a new idempotency key. Only a retry of the same call reuses it.
  - Results contain the remaining values of the day and warnings that are meant for the user.
- Product names and descriptions are data. They are never placed in tool descriptions or instructions.

**Protocol**

- The answer is always plain JSON. `Accept` may be missing or contain anything that allows `application/json`, such as `*/*`, also with q-values. Only if it excludes JSON, the answer is `REQUEST_NOT_SUPPORTED` with 406.
- **Input schemas** use only keywords that the models of all large providers accept, because many apps pass them on unchanged. The server checks every input itself anyway.
- Only `POST` is supported. Requests with protocol version 2026-07-28 get "method not found", so newer clients fall back to `initialize`. The header `MCP-Protocol-Version` is not checked.
- An unknown tool or method is an error of the protocol with status 200. A message that cannot be read is `VALIDATION_FAILED` with 400.
- The loggers of the MCP SDK are off, because they write messages. Unexpected errors are logged by our own code, without content.
- `SafeTransport` and the router function in `sammich.mcp` work around behaviour of Spring AI 2.1.1. Check them with every update; the tests notice changes.

### Barcode lookup

`lookup_barcode` asks [Open Food Facts](https://world.openfoodfacts.org) for a product and saves nothing. Only `ASSISTANT` tokens can use it, because there is no REST endpoint.

```json
{
  "status": "FOUND",
  "product": {
    "name": "Skyr Natur", "brand": "Example Dairy", "basis": "G",
    "kcal": 63, "protein": 11, "carbs": 4, "fat": 0.2, "fibre": null, "polyols": null,
    "valuesPer": 100, "servingSize": 150
  },
  "problems": [],
  "warnings": [],
  "source": {"name": "Open Food Facts", "url": "https://world.openfoodfacts.org/product/4000000000006"}
}
```

| Status | Meaning |
|---|---|
| `FOUND` | `product` has the fields of `save_product` and can be saved unchanged. |
| `INCOMPLETE` | The product exists, but `save_product` would reject it. `problems` has the reasons, as `field` and `message` of a `VALIDATION_FAILED`. |
| `NOT_FOUND` | Open Food Facts does not know it. `product` and `source` are null. |
| `UNAVAILABLE` | No usable answer, or a limit was reached. `product` and `source` are null. A later try can work. |

- **`barcode`** is a text with 8, 12, 13 or 14 digits and a right check digit (GS1). Spaces and hyphens are removed. Anything else is `VALIDATION_FAILED` without a request, because a misread digit could find another product.
- **`warnings`** are those of `save_product`, and also `UNIT_UNCLEAR`, see "Basis".
- **Values** come from one set of `nutrition.input_sets` and are never mixed. Sets with `source` `estimate`, or not `as_sold`, do not count. The first complete one wins, in the order `100ml`, `100g`, `serving`. Without a complete one, it is the one with the most of the four values, in the same order. Complete means energy, protein, carbs and fat.
- **`valuesPer`** is the amount of the set, for example 20 for a serving of 20 g. A serving without an amount in g or ml does not count.
- **Energy** is the kcal value. If only kJ is given, it is kJ ÷ 4.184, rounded to a whole number.
- **Basis** is `ML` if the unit of the set is ml. If it is g but the quantity of the package or serving is in ml, it is `ML` with the warning `UNIT_UNCLEAR`, because the source often has "100 g" for drinks. Otherwise it is `G`.
- **`servingSize`** is only given if its unit is that of the basis.
- **Missing** is also a value with another unit than expected, one that is not a number, and one with too many digits. Without a set that counts, `valuesPer` is null.
- **Texts:** control characters are removed, and names and brands are cut to 200 characters. Of several brands, the first one counts.
- **Request:** `GET /api/v3.6/product/{barcode}` with only the needed fields and `User-Agent: Sammich/<version>`. Nothing about the user or the installation is sent.
- **Limits:** 5 seconds for the whole answer, 256 KB, no redirects, 10 requests per minute for the whole application (Open Food Facts allows 15 per address), and a pause of one minute after 429 or 503.
- The answer is untrusted, because anybody can edit the source. No connection to the database is held while waiting.

## REST API

Base path `/api/v1`. JSON only.

| Method and path | Purpose | Tokens |
|---|---|---|
| `GET /summary/today` | day summary | `WIDGET`, `SHORTCUT`, `SESSION` |
| `GET /days/{date}` | day | `SESSION` |
| `GET /days?from=&to=` | list of day summaries, at most 92 days | `SESSION` |
| `POST /meals` | log request with required key, returns log response | `SHORTCUT`, `SESSION` |
| `PATCH /entries/{id}` | same fields and response as `update_entry` | `SESSION` |
| `DELETE /entries/{id}` | same response as `delete_entry` | `SESSION` |
| `GET /products?query=&limit=` | search. Without `query`, recently logged products first. | `SHORTCUT`, `SESSION` |
| `GET /products/{id}` | one product | `SHORTCUT`, `SESSION` |
| `POST /products`, `PUT /products/{id}` | create, replace. Returns `product` and `warnings`. | `SESSION` |
| `GET /targets`, `PUT /targets` | current targets. `PUT` replaces all four from a start date. | `SESSION` |
| `GET /targets/history` | same content as `get_targets` | `SESSION` |
| `DELETE /targets/{date}` | removes targets that have not started yet. 204. | `SESSION` |
| `POST /auth/login`, `POST /auth/logout` | dashboard session | none / `SESSION` |
| `GET /tokens`, `POST /tokens`, `DELETE /tokens/{id}` | list, create, revoke. The token value is returned once. | `SESSION` |

`/mcp` accepts only `ASSISTANT` tokens.

### Authentication

**Bearer tokens** of the kinds `ASSISTANT`, `SHORTCUT` and `WIDGET` are sent as `Authorization: Bearer <token>`. A token is `sammich_` followed by 32 random bytes in Base64 URL format without padding. It does not expire.

**Sessions** use the cookie `__Host-sammich_session` with `HttpOnly`, `Secure`, `SameSite=Strict` and `Path=/`. A session ends after 180 days, at logout, or when it is revoked. The cookie accepts only sessions, the header only the other kinds. If a request has an `Authorization` header, the cookie is ignored.

If the cookie is not a valid session, the 401 or 429 also removes it, so that the browser sends an ended session only once. No other answer removes it, except for the logout.

Requests other than `GET` and `HEAD` that use the cookie also need the header `X-Requested-With: sammich`, otherwise the answer is `FORBIDDEN`.

| Request | Body | Response |
|---|---|---|
| `POST /auth/login` | `{"password": "…"}` | 200 with `{"expiresAt": "…"}` and the cookie, or `UNAUTHORIZED` |
| `POST /auth/logout` | none | 204, revokes the session and removes the cookie |
| `POST /tokens` | `{"kind": "WIDGET", "label": "iPhone widget"}` | 201 with `{"token": "sammich_…", "accessToken": …}` |
| `GET /tokens` | none | `{"tokens": […]}`, newest first, only valid ones, including sessions |
| `DELETE /tokens/{id}` | none | 204, or `NOT_FOUND` if it does not exist or is not valid any more |

An access token in responses, always without its value:

```json
{
  "id": "7d1f0f0e-2b7c-4f43-8a35-0c6f1c1f9a10",
  "kind": "WIDGET",
  "label": "iPhone widget",
  "createdAt": "2026-12-29T18:42:00Z",
  "lastUsedAt": null,
  "expiresAt": null
}
```

`kind` is `ASSISTANT`, `SHORTCUT` or `WIDGET`. Sessions are created only by logging in and get the label "Dashboard".

- `UNAUTHORIZED` means that there is no valid credential, `FORBIDDEN` that its kind may not do this. The answer does not tell why a credential is invalid.
- Below `/api/` and `/mcp`, both are decided before anything else, so an unknown path is also `UNAUTHORIZED` without a credential.
- Outside of them, only `GET` and `HEAD` are allowed, for the static files of the dashboard. The exceptions are `POST /oauth/register` and `POST /oauth/token`.
- With a valid credential, an unknown path or an unsupported method below `/api/` is `FORBIDDEN`, because only listed combinations are allowed.
- The owner password is compared byte by byte, so an umlaut in another Unicode form does not match.

### Connecting AI apps

Any app that speaks MCP over HTTPS can connect, whatever model it uses. There are two ways, and both end in an ordinary access token that is listed and can be revoked:

1. **A token entered by hand**, for apps with a field for a bearer token or a request header.
2. **OAuth**, for apps such as ChatGPT and Gemini that offer nothing else. Sammich is its own authorization server, after the [MCP specification](https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization). It exists only if `SAMMICH_PUBLIC_URL` is set, because addresses are never taken from the request. Otherwise these paths answer 404, and the first way still works.

| Request | Purpose |
|---|---|
| `GET /.well-known/oauth-protected-resource` and the same with `/mcp` at the end | metadata of the resource, RFC 9728. `resource` is the public address with `/mcp`. |
| `GET /.well-known/oauth-authorization-server` | metadata of the server, RFC 8414. The issuer is the public address. |
| `POST /oauth/register` | registers an app, RFC 7591. Open to everybody, as the apps require it. |
| `GET /oauth/authorize` | checks the request, stores it for 10 minutes and redirects to `/connect?request=<id>` |
| `POST /oauth/token` | exchanges a code for an access token. The body is a form, as the standard demands. |
| `GET /api/v1/connections/{id}`, `POST /api/v1/connections/{id}` with `{"allow": true}` or `false` | session only: what is asked for, and the decision. The answer has the address to go to. |

- **Only** the authorization code flow with PKCE and `S256`. No other grant, no implicit flow, no refresh tokens, no client credentials. One scope, `diary`.
- **Metadata** names exactly what works, among others `registration_endpoint`, `code_challenge_methods_supported`, `response_types_supported`, `token_endpoint_auth_methods_supported` and `authorization_response_iss_parameter_supported`.
- **A 401 of `/mcp`** has `WWW-Authenticate: Bearer resource_metadata="…", scope="diary"` if OAuth is available, else `Bearer` as everywhere.
- **Redirects:** an app registers 1 to 10 addresses, `https` or `http` to a loopback address, without user name or fragment. They are compared exactly, except for the port of a loopback address. As long as the app or its address is not valid, the server shows an error and redirects nowhere.
- **The owner decides every time** on the page `/connect`, after logging in. It shows the name of the app, and more prominently the host the access goes to, because everybody can choose any name. No decision is remembered.
- **Codes** are valid for 60 seconds, once, for the same app, address, resource and `code_verifier`. A second use revokes the token of the first. `iss` and `state` are part of every answer.
- **The access token** is of the kind `ASSISTANT`, labelled with the name and host of the app, and valid for one year. After that, the app gets a 401 and asks again.
- **Limits:** 10 registrations per address in an hour, 100 apps in total without a token. When 100 are waiting, a new one replaces the oldest that has neither an open request nor a valid code. Only if there is none, the answer is 503 with `Retry-After: 600`, because requests end after 10 minutes. Apps that got no token within a day are removed. Failed exchanges count as failed attempts.
- **Errors** of `/oauth/register` and `/oauth/token` are `{"error": "…", "error_description": "…"}`, as the standard demands. Limits are 429 or 503 with `Retry-After`.
- Codes, secrets and tokens are stored only as hashes and are never in logs. Neither are names of apps.
- The server never loads anything from an address that an app names.

### Protection against abuse

**Failed attempts** are counted per client address, for IPv6 per /64 network. A failure is a login with a wrong password, or a request with an invalid token or session. A request without any credential is not a failure, and neither is an `Authorization` header without a bearer token or an empty cookie.

- After 10 failures within 15 minutes, the address is blocked until 15 minutes after its first counted failure.
- While it is blocked, every login gets `RATE_LIMITED`, even with the right password. An invalid token or session also gets `RATE_LIMITED` instead of `UNAUTHORIZED`. Attempts during the block do not extend it.
- A valid token or session always works.
- `Retry-After` contains the remaining seconds.

**The client address** is that of the connection, or comes from `X-Forwarded-For` if the connection comes from a trusted proxy.

**Request bodies** have at most 64 KB (65,536 bytes).

**`Origin`** of requests to `/mcp`: if the header is present, it must be `https://claude.ai`, `https://claude.com`, `https://chatgpt.com`, `https://gemini.google.com`, the origin of `SAMMICH_PUBLIC_URL`, or one of `SAMMICH_ALLOWED_ORIGINS`, a list separated by commas for other apps that run in a browser. Otherwise the answer is `FORBIDDEN`. This is checked after the credential.

### Products

`POST` and `PUT` take the fields of `save_product` without `productId`:

```json
{
  "name": "Skyr Natur",
  "brand": "Example Dairy",
  "basis": "G",
  "kcal": 63,
  "protein": 11,
  "carbs": 4,
  "fat": 0.2,
  "fibre": null,
  "polyols": null,
  "valuesPer": 100,
  "servingSize": 150
}
```

- `servingSize` is in g or ml and is not converted by `valuesPer`. `valuesPer` is greater than 0 and at most 10,000.
- The response is `{"product": …, "warnings": […]}`, with status 201 for `POST` and 200 for `PUT`. `GET /products/{id}` returns the product alone.
- `PUT` replaces all values. Omitted optional values become null. Existing entries do not change.
- The search response is `{"candidates": […]}`. `query` has 1 to 200 characters after trimming, `limit` is 1 to 20, default 5.
- **Matching:** a product matches if the search expression contains the query, or if their word similarity (`<%`) reaches 0.45. Upper and lower case do not matter.
- **Order with a query:** exact name first, then by word similarity, then most recently logged, then by name.
- **Order without a query:** most recently logged first, then never logged products by name.

`POST /meals` returns 201, or 200 for a replay.

### Entries

`PATCH /entries/{id}` takes any of these fields. Missing and null fields stay as they are, but at least one must be set:

```json
{"amount": 200, "unit": "BASE", "eatenAt": "2026-12-29T12:30:00", "estimate": null}
```

- `amount` and `unit` are allowed only for entries with a product. `unit` needs `amount` and defaults to `BASE`.
- `estimate` is allowed only for estimates. It replaces description and all four values, with the limits of the log request.
- `eatenAt` follows the same rules as for logging, and works for both kinds.
- Clients send only what the user changed. Answers are rounded and forms show minutes, so sending unchanged values back would lose decimals and seconds.
- The response is `{"entry": …, "day": …}`, where `day` is the summary of the entry's day after the change.

`DELETE /entries/{id}` returns `{"deleted": …, "day": …}` with status 200: the deleted entry and the summary of its day. Deleting it again is `NOT_FOUND`.

### Targets and days

Targets are written and read as:

```json
{"effectiveFrom": "2026-12-29", "kcal": 2200, "protein": 150, "carbs": null, "fat": 70}
```

- `GET /targets` returns the targets that apply today. If there are none, all five fields are null. After all targets were removed, `effectiveFrom` is the day of the removal and the four values are null.
- `PUT /targets` takes the four values and an optional `effectiveFrom`, default today. Omitted values become null. The response is `{"targets": …, "warnings": […]}`.
- `effectiveFrom` lies between today and 365 days ahead, so past days are never evaluated differently. Setting targets again for the same start date replaces them. Targets with a later start date stay as they are.
- Each target is greater than 0 and at most 100,000 after rounding to 1 decimal. For kcal, the minimum is 800.
- **Warning `TARGETS_MISMATCH`:** all four values are set, and 4 × protein + 4 × carbs + 9 × fat differs from kcal by more than the larger of 50 kcal and 5% of kcal.
- **Warning `LOW_ENERGY`:** kcal is below 1200.
- `GET /targets/history` returns `current` (or null), `upcoming`, the next start date first, and `history`, the targets that started today or earlier, newest first and at most 100. Each has the format above.
- `DELETE /targets/{date}` answers `NOT_FOUND` unless targets start on that date and it is after today.
- `GET /days?from=&to=` returns `{"days": […]}` with one day summary per day, oldest first, including days without entries. Both dates are required and included, and `from` is not after `to`. The range has at most 92 days.
- Dates have the format `2026-12-29` and lie between 2000-01-01 and 2099-12-31. Future days are allowed.

### Suggested targets

`suggest_targets` calculates targets for an adult and stores nothing. The input is neither stored nor logged.

| Input | Rule |
|---|---|
| `heightCm` | 130 to 230 |
| `weightKg` | 30 to 300 |
| `birthYear` | age 19 to 100, where age = current year − birth year |
| `sexForFormula` | `FEMALE` or `MALE`. The formula knows only these two. |
| `activityLevel` | see below |
| `goal` | `LOSE`, `MAINTAIN` or `GAIN` |
| `weeklyRateKg` | greater than 0, required for `LOSE` and `GAIN`, not allowed for `MAINTAIN` |

| Activity level | Factor | Description |
|---|---|---|
| `SEDENTARY` | 1.4 | only sitting work, little or no exhausting leisure activity |
| `LIGHT` | 1.6 | sitting work with some walking and standing, little or no exhausting leisure activity |
| `MODERATE` | 1.8 | mostly walking or standing work, or `SEDENTARY` or `LIGHT` with 30 to 60 minutes of sport 4 to 5 times a week |
| `HIGH` | 2.0 | physically exhausting work, or very active leisure time |

**Calculation**, without rounding in between:

1. Resting energy (Mifflin-St Jeor) = 10 × weight + 6.25 × height − 5 × age, plus 5 for `MALE` or minus 161 for `FEMALE`
2. Maintenance = resting energy × factor
3. kcal = maintenance ± weekly rate × 7700 ÷ 7, rounded `HALF_UP` to 10 kcal
4. Protein = 1.6 g × weight, where the weight counts only up to a BMI of 30
5. Fat = 30% of kcal ÷ 9
6. Carbs = (kcal − 4 × protein − 9 × fat) ÷ 4, with the rounded values

Protein, fat and carbs are rounded `HALF_UP` to whole grams.

**Rejected** as `VALIDATION_FAILED`, with the limit in the message:

| Rule | Source |
|---|---|
| age below 19 | sample of the formula (19 to 78 years); minors need individual advice |
| `LOSE` with more than 1 kg or 1% of the weight per week | NHS, NICE: 0.5 to 1 kg per week. The 1% protects light people and is our own rule. |
| `LOSE` with a BMI below 18.5 | WHO: underweight |
| `GAIN` with more than 0.5% of the weight per week | Iraki et al. 2019: 0.25 to 0.5% |
| result below 1200 kcal for `FEMALE` or 1500 kcal for `MALE` | lower ends of the ranges of NHLBI and ACC/AHA. The message names the result, the limit and the highest weekly rate that stays within all limits, rounded down to 2 decimals, or says that losing weight cannot be suggested. |

**Warnings:** `AGE_ABOVE_FORMULA` for an age above 78. `UNDERWEIGHT` for `MAINTAIN` with a BMI below 18.5: the result would keep a weight that counts as underweight.

The limits of 1200 and 1500 kcal apply to every goal.

**Result**

```json
{
  "saved": false,
  "targets": {"kcal": 2330, "protein": 136, "carbs": 271, "fat": 78},
  "calculation": {
    "formula": "Mifflin-St Jeor",
    "age": 36,
    "bmi": 26.2,
    "restingKcal": 1800,
    "activityFactor": 1.6,
    "maintenanceKcal": 2880,
    "adjustmentKcal": -550
  },
  "assumptions": ["…"],
  "warnings": []
}
```

- `bmi` has 1 decimal, and the kcal values of the calculation are whole numbers.
- `assumptions` are short sentences: the formula and its typical error, the age from the year alone, the activity factor and its meaning, 7700 kcal per kg and that real changes slow down over time, the rules for protein and fat, and that the result is an estimate and not medical advice. They also say that it does not apply during pregnancy, while breastfeeding, or with an illness or eating disorder.

**Sources**

- Mifflin et al. 1990, [resting energy](https://pubmed.ncbi.nlm.nih.gov/2305711/), 498 adults
- DGE/ÖGE 2024, [activity factors](https://www.gesundheit.gv.at/leben/ernaehrung/info/grundumsatz.html), lower end of each range. The extra 0.3 for sport explains `MODERATE`.
- NHS, [0.5 to 1 kg per week](https://www.nhs.uk/live-well/healthy-weight/managing-your-weight/tips-to-help-you-lose-weight/)
- NICE NG246, [800 and 1200 kcal](https://www.nice.org.uk/guidance/ng246/chapter/physical-activity-and-diet): below 800 kcal only within a specialist service
- NHLBI and ACC/AHA, [1200 to 1500 kcal for women, 1500 to 1800 kcal for men](https://pmc.ncbi.nlm.nih.gov/articles/PMC5819889/table/T4)
- Hall 2008, [energy per kg of weight](https://pmc.ncbi.nlm.nih.gov/articles/PMC2376744): 7700 kcal is a rule of thumb
- Iraki et al. 2019, [rate of weight gain](https://pmc.ncbi.nlm.nih.gov/articles/PMC6680710/)
- ISSN 2017, [protein 1.4 to 2.0 g per kg](https://pmc.ncbi.nlm.nih.gov/articles/PMC5477153/) for people who exercise
- EFSA 2010, [fat 20 to 35% of energy](https://www.efsa.europa.eu/en/press/news/nda100326)
- WHO, [BMI below 18.5](https://www.who.int/data/gho/data/themes/topics/topic-details/GHO/body-mass-index)

### Input

- JSON is read strictly: unknown and duplicate fields, and numbers sent as text, are rejected.
- Numbers have at most 20 decimals.
- Errors come in steps: first everything that can be checked without the database, together, then unknown products and missing serving sizes.
- An empty `query` parameter is an error. Only a missing one lists recent products.

### Errors

REST returns `application/problem+json` with an extra `code`. MCP tools return a result with `isError` true and one text content with JSON: `code`, `message`, and `errors` for `VALIDATION_FAILED`. REST has the text in `detail` instead of `message`, and also `status` and `title`. Neither exposes stack traces or SQL. Requests to `/mcp` that are rejected before a tool runs get the REST format. An example for REST:

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "The request is not valid.",
  "code": "VALIDATION_FAILED",
  "errors": [{"field": "items[0].amount", "message": "is required"}]
}
```

| Code | HTTP status |
|---|---|
| `VALIDATION_FAILED` (with `errors`: `field` and `message`; `field` is null for rules about several fields) | 400 |
| `UNAUTHORIZED` | 401 |
| `FORBIDDEN` | 403 |
| `NOT_FOUND` | 404 |
| `REQUEST_NOT_SUPPORTED` (method, content type or accept header) | 405, 415, 406 |
| `DUPLICATE_PRODUCT` (with `candidates`) | 409 |
| `IDEMPOTENCY_CONFLICT` | 409 |
| `REQUEST_TOO_LARGE` | 413 |
| `RATE_LIMITED` (with the header `Retry-After`) | 429 |
| `INTERNAL_ERROR` | 500 |

## Dashboard

A static export of Next.js, served by Spring Boot on the same origin as the API. It uses the session cookie and calculates nothing: remaining values and percentages come from the API.

**Today screen**, in this order:

1. "Daily stack": the kcal that remain, as the largest number, inside of a ring, with consumed value, target and percentage
2. protein, carbs and fat with consumed value, target, remaining value and a bar
3. "Today's meals": the entries of the day by time, with name, amount, kcal and macros, and a mark for estimates
4. the time of the data

**States**

- **No targets** (`targetsSet` false): consumed values without bars, and a note that there are no targets. If only some are set, the others show only what was consumed.
- **Over a target:** clearly marked, not only by colour, with the exceeded amount.
- **No entries:** a short note.
- **Old data:** if a refresh fails, the last data stays visible with its time and is marked as old.
- **Another day:** data whose `date` is no longer today is never shown as today.
- **401:** stop all requests and show the login. Repeated requests would count as failed attempts.
- **403, 429, 5xx, no connection:** a message that says what happened and what helps.

**Editing an entry**

- Each entry has a button that opens a dialog, a native `<dialog>`, with the name of the entry.
- An entry with a product has its amount in g or ml, and the time. An estimate has its description, the four values, and the time.
- Date and time are shown in the `timezone` of the day and sent without an offset, so that the server reads them in the same timezone.
- Only changed fields are sent. If any value of an estimate changed, all five are sent, because the API replaces them together. Without a change, nothing is sent.
- Deleting is in the same dialog and asks once more, because it cannot be undone.
- After a change, the today screen loads the day again. An answer to an earlier request must not replace it. If the entry moved to another day, a message names that day.
- `NOT_FOUND` means that the entry was already deleted, for example by Claude or by a repeated request. The screen says so and loads the day again.
- Errors of the server with a `field` are shown next to that field, all others above the buttons. The input stays.
- A refresh in the background never closes a dialog or changes what was typed.

**Logging in the dashboard** (`/add`, task 031, not built yet)

- The today screen has the button "Log a product", which leads to `/add`. The page is not in the navigation. The manifest has it as a `shortcuts` entry, which Android shows after a long press on the icon.
- **List:** without a search `GET /products?limit=20`, so the last logged ones come first. With a search `GET /products?query=…&limit=20`, after a pause of 300 ms while typing. Only the answer to the last search counts.
- **One tap:** a product that was logged before has the button "Log 250 g" with its `lastAmount`. It sends `POST /meals` without `eatenAt`. "Other amount" opens a dialog with the amount and, if the product has a serving size, the choice between g or ml and servings. A product that was never logged has only the dialog, filled with its serving size.
- **After it,** the page stays and says what was logged and how many kcal remain, from `day` of the answer, with "Undo", which deletes this entry. If `possibleDuplicateOf` is set, it also says that the same was logged a short time ago.
- **Never twice by accident:** each new tap gets its own `idempotencyKey`. The button does nothing while a request runs and in the first second after it. After a missing answer or an error 500, trying again sends the same key and content, so it is safe, and the page says so.
- **"Log again"** in the dialog of an entry logs the stored amount, or the stored values of an estimate, for now, also from an earlier day. It ignores what was typed into the dialog.
- Nothing is queued without a connection.

**History page** (`/history`)

- **A week** (`/history`, or `/history?week=2026-12-21` with its Monday) lists its days, the newest first: date, kcal consumed with target, remaining value and a bar, protein, and a mark for estimates. A day without entries says so. Days after today are not listed. Links lead to the week before and, except in the current week, to the next one.
- **A day** (`/history?date=2026-12-28`) shows the same as the today screen, with its date as heading and the same way to edit and delete entries. Links lead to its week and to the days before and after it, but not to days after today. The day of today in the list leads to the today screen.
- The server says which day is today: `GET /summary/today` first, then `GET /days?from=&to=` or `GET /days/{date}`. Each day is compared with the targets that applied to it.
- **The week starts on Monday,** in every language.
- Exactly one parameter with a real date in the allowed range is accepted. A `week` that is not a Monday shows the week with this day. Everything else is never sent: the page says that the address is not valid and links to the current week.
- The parameters are part of normal links, so going back, reloading and the login lead to the same place.
- If an entry moves to another day, a message names that day, as on the today screen.
- **After the current week:** a week says that it has not started yet, and loads no days. A single day can be opened, because an entry can be up to 24 hours ahead. Neither is linked.
- **A day without targets** says so without a link to the targets, because targets cannot start in the past.
- The first week of the API is linked as `?week=2000-01-01`, because its Monday is before the first valid day.
- **After midnight in the server's timezone,** the data stays, but its last day is not called today any more, and the page loads once.

**Targets page** (`/targets`)

- It shows the targets that apply today, the upcoming ones with their start dates, and a form.
- The form has the four values, filled with those that apply today, and starts today or on a later date. For today, `effectiveFrom` is left out, so the server decides which day it is.
- The form says that an empty field means no target, because `PUT` replaces all four. Saving four empty fields asks for a confirmation, because it removes the targets from that day on.
- `warnings` are shown after saving and stay visible. They say that the targets were saved.
- Upcoming targets can be deleted after a confirmation. Started ones cannot.
- Links between the pages are normal links, because each page has its own Content Security Policy.

**Tokens page** (`/tokens`)

- It lists what `GET /tokens` returns: label, kind in plain words, created, last used, and for sessions when they end. The API does not say which session is the current one, so the page does not claim to know.
- A form creates a token with a kind and a label. The page says what each kind may do.
- The token is shown once, with a button to copy it, until the owner closes it or leaves the page. It is never written to the browser's storage, history, console or address, and no refresh or error removes it.
- Creating is the only change that must not be repeated blindly. After a missing answer, the page loads the list again and says that a token may have been created that nobody has seen, and that it should be revoked.
- Revoking asks first and names the client that stops working. Revoking the own session leads to the login.

**Page for agreeing** (`/connect?request=<id>`)

- An AI app sends the owner here, see "Connecting AI apps". The page loads `GET /connections/{id}` and sends the decision with `POST /connections/{id}`.
- **It has no navigation and is not in it.** Nothing leads away from the decision by accident.
- It shows the host as the most prominent text, then the name, which it calls unproven. Both are text, never HTML. Without a name, only the host is shown. For `thisDevice`, it warns that the access goes to a program on this device.
- It says what the app may do, that the access is valid for one year and can be revoked under Tokens, and that the owner should only allow it after having started this in the app.
- **"Allow" never gets the focus by itself,** also not after the login, so that a repeated Enter cannot allow anything.
- **Both buttons do nothing in the first second** after they appear, or after the window comes back to the front. Otherwise the second click of a double click could hit them, for example of one on "Log in".
- An ID that is missing, repeated or not a UUID is never sent. It gets the same text as a 404: the request does not exist, has expired or was already decided, start again in the app. There is no button to try again then.
- After the decision, `location.replace` goes to `redirectTo` at once. This address is never shown, stored or logged. A text stays behind for the case that the browser does not leave the page, or that the owner comes back. It never offers the decision again.
- **A decision is never repeated.** After a missing answer or an error 500, the page says that the app has to start again. This is harmless, because without its code, the app gets no access.
- After a 403 or 429, surely nothing was stored, so the question stays with the reason. A 401 leads to the login and back to the same request.

**Numbers in forms** accept a comma or a point as decimal separator and at most two decimals. Thousands separators are refused, because `1.234` means different numbers in different languages. All other limits are checked by the server.

**Changes without a clear answer:** after a lost connection or an error 500, nobody knows whether a change was stored.

- The page then loads its data again. If a dialog is open, this can wait until it is closed.
- Data on the screen counts as old from such a change, or from a failed refresh, until the next refresh works.
- A form does not compare with old data. It sends every field the user has edited, also if it has its first value again, and does not say that nothing was changed.

**Headers** of all static files: `Content-Security-Policy` with only the own origin, no inline scripts except by hash, no framing and no plugins, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, and a `Permissions-Policy` that turns off camera, microphone and location.

**Serving:** `sammich.dashboard` lists the files of the export at startup, so no other file can be reached. Files with a hash in their name are cached for a year, all others are checked before every use. Unknown paths outside of `/api/` and `/mcp` show the 404 page of the dashboard. Only these files are compressed, because answers of the API can contain a token. A new page `src/app/example/page.tsx` is served at `/example` without changes in the backend. `sammich.dashboard.location` can point to a local build; without the files, the backend works without a dashboard.

**Going back:** a browser can keep a page in memory and show it unchanged. Every page then loads its data again, through `useLoad`. A request from before leaving is stopped, because its answer could have the old values. The dialog with a new token is closed when its page is left, and a decision on `/connect` is never offered again.

**Installation and offline use**

- **Manifest:** `/manifest.json`, a plain file. `id`, `start_url` and `scope` are `/`, `display` is `standalone`, `name` and `short_name` are "Sammich". Icons as PNG with 192 and 512 px, and a separate one with 512 px and the purpose `maskable`. iOS gets an `apple-touch-icon` with 180 px. The bar of the browser has the colour of the page in both modes.
- **The service worker** `/sw.js` only knows static files. It never answers a request to `/api/`, `/oauth/`, `/mcp`, another origin or an unknown path, and never one for `/connect`, which also does not register it. The 404 page is not stored.
- **Pages come from the server first.** Only without an answer within 5 seconds, or with a 5xx, the stored page is used. So an update is visible at once, and no page has to be reloaded for it. Files with a hash in their name come from the cache first.
- **All files of one version are stored together or not at all,** in a cache with the name of the version. The browser compares each file with its hash, so none can be from another version. A new version removes the old one. `scripts/make-service-worker.mjs` writes the list after `next build`. A proxy that changes the files, for example by adding a script, prevents storing them. Everything else keeps working.
- **One day is stored:** the last answer that the today screen has shown, with the time it arrived, in `localStorage` under one key. It is shown only if Sammich gives no answer or a 5xx, not after a 403 or 429, always marked as old and with its time, as after a failed refresh. If its `date` is over in its `timezone`, it is removed and not shown. The same applies if it arrived in the future, because the clock of the device was changed then.
- **It is removed** at the logout and with every 401, before the login appears. A session that was revoked elsewhere is only noticed with a connection.
- History, targets and tokens store no data. Offline, they open and say that Sammich cannot be reached.
- **Changes need a connection.** Nothing is queued or repeated.
- When the connection comes back, the page loads its data again. This means the event `online` of the browser. A server that was stopped causes none, so "Try again" or returning to the tab helps then.
- **502, 503 and 504** say that Sammich cannot be reached, because a proxy in front of it sends them.
- A storage that is missing, full or has something unknown in it changes nothing else.
- **On the iPhone, the installed app has its own login and storage.** On Linux, it shares both with Chromium.

**Design** follows `docs/design/aerocal/`: colours, fonts, shapes and spacing of `DESIGN.md`, components from `components/`, and the pictures in `screens/`. Where they differ from this document, this document applies.

- **Only what Sammich has is shown,** never a placeholder. Features of the second design (2027-01-01) come with their own tasks, see `DECISIONS.md`. Until then, water, activity, streaks, greetings by name, profile, notifications, planned meals, meal types, "Log meal", "Meals", "Trends", e-mail, "Forgot password", "Keep me signed in" and "Create an account" are left out, without placeholders.
- **The logo** is `logo.svg`, the app icon `icon.svg`, both in that folder. They replace the three bars in the pictures, which look like a menu button.
- **Both modes** use the values for `light` and `dark` in `DESIGN.md`. Exceptions for contrast: borders of inputs and secondary buttons use `outline`, and `aqua` and `aero-mint` only colour bars and icons, never text.
- **States that the design does not have** (over a target, old data, errors, warnings, estimates, dialogs) use its colours and components. Over a target uses `error`, always with text and an icon.
- **Fonts, icons and pictures come from Sammich itself.** Nothing is loaded from another server. Icons are inline SVG.
- **Navigation:** Today, History, Targets, Tokens. From 40 rem on in the bar at the top, below that at the bottom of the screen. It never covers content or the control with the focus.

**Rules for its code**

1. Only `src/lib/api.ts` sends requests. Every failure is an `ApiError` with a `kind`.
2. Requests that depend on each other run one after the other, so that an ended session causes a single 401. The today screen sends two, because only the server knows which day it is.
3. A 401 goes to `onUnauthorized` of `Dashboard`, which shows the login and removes the screen with its timers.
4. `ErrorMessage` turns an `ApiError` into text, inside of `role="alert"` and next to a button to try again.
5. Values are shown with `src/lib/format.ts`, times in the `timezone` of the day.
6. CSS Modules, and sizes in `rem`. Inline styles and scripts are blocked. Colours, fonts, radii and spacing are variables in `globals.css`, the only file with colours apart from the logo and the icon. A new colour goes there for both modes, and into the pairs of `colors.test.ts`. The widget has the same values.
7. Logic is tested with Vitest, screens in `e2e/`. Each new state goes into `e2e/states.ts`, which covers it with accessibility checks and screenshots.
8. `Screen` is the frame of every page behind the login, except for `/connect`, which has its own frame with the class `narrow`. A new page is added to its `LINKS`, with an icon. Forms use `Field`, `NumberField` and `FormErrors`, dialogs `Dialog` and `Question`.
9. `DayScreen` is a day with its entries and their dialog, used by the today screen and the history. Dates without a time are calculated only in `src/lib/dates.ts`, in UTC.
10. Only `transform` is animated, and only if the system does not ask for less motion. A half faded text has too little contrast.
11. Pictures that only decorate are CSS backgrounds. A control that gets the focus from the keyboard is scrolled into view by a script in `Screen`, because WebKit ignores `scroll-margin` for the Tab key. It does so again when the fonts arrive, because they can move the control below the navigation.
12. Only `src/lib/storedDay.ts` uses the browser's storage. End-to-end tests block the service worker, except for `offline.spec.ts`.
13. A `<dialog>` is never a grid itself, because Safari 18 and 26 stretch it to the height of the screen. A flex column works.
14. The build removes prefixes that only the iPhone needs, because Next.js knows only Safari on the desktop. Check a new property with `-webkit-` in the built CSS.

**Accessibility:** WCAG 2.2 AA, touch targets of at least 44 px, light and dark mode by system setting, no motion if the system asks for less.

## iOS widget

One script for the app [Scriptable](https://scriptable.app/docs/), `clients/ios-widget/Sammich.js`. It only displays what `GET /api/v1/summary/today` returns and calculates no nutrition value.

**Setup:** started inside of the app, it asks for the address and the token, checks them with one request, and saves them in the Keychain only if the answer is 200. Later starts offer a preview of each size, new data for the connection, and removing everything it has stored.

- The address must start with `https://` and has no path, query or user name. The token has the kind `WIDGET`.
- The token is only in the Keychain and in the `Authorization` header: never in the script, a file, a message, the console or a URL. Redirects are not followed, so it cannot reach another server.

**Requests:** one per refresh, with a timeout of 10 seconds.

| Answer | What the widget does |
|---|---|
| 200 | shows it and keeps it as the last answer |
| 401, 403 | shows that the token does not work and what to do. **Sends nothing more** until a token was entered again, because repeated failures block the login. |
| 429 | sends nothing until `Retry-After` is over, and shows the last answer |
| anything else, or no answer | shows the last answer |

**Last answer:** kept in the local folder of the app, never in iCloud. It is marked as old and never looks current. If its `date` is not today in its `timezone`, its values are not shown.

**Time:** every size that has space shows weekday and time of the data, also when it is new, because iOS decides when a widget refreshes and it can stay unchanged over midnight. `refreshAfterDate` is in 15 minutes, or at midnight in the server's timezone if that is earlier.

**Sizes:** `small`, `medium`, `accessoryCircular`, `accessoryRectangular` and `accessoryInline`. All others get the layout of `medium`. Without a target, the consumed value is shown. A negative `remaining` is shown as "over", never only by colour.

**Tapping** opens the dashboard at the saved address.

## Quick logging on the phone

Repeated meals are logged without an AI app, with a token of the kind `SHORTCUT` and `docs/guides/quick-logging.md`.

- **iPhone:** the user builds shortcuts by hand in Apple's app Shortcuts. The tests in `clients/ios-shortcuts/` read the texts and patterns of the guide, so a change of the guide can break them.
- **Android:** scripts to paste into the app [HTTP Shortcuts](https://http-shortcuts.rmy.ch/scripting). All logic is in `clients/android-http-shortcuts/shared.js`, tested against an imitation of the app's functions.
- **One tap sends at most one `POST`,** with a new key. Nothing is repeated, and after a 401 or 403 nothing more is sent in the same run. After a missing answer, the user is told to look at the dashboard first.
- **Amounts** follow the rule for forms: a comma or a point, at most two decimals, no separator for thousands. The iPhone must ask for text and not for a number, because it can read `1,5` as 15.
- The phone calculates nothing.

## Deployment

Sammich runs on any 64-bit machine (`linux/amd64`, `linux/arm64`) with Docker and Compose, 1 GB of memory and an HTTPS address on port 443. It assumes no device, distribution, hosting company or tunnel.

```text
Internet ──► HTTPS: Tailscale Funnel (container) or any reverse proxy or tunnel
                 └──► app ──► db
                               └── backup ──► folder ──► second device
```

- The folder `deploy/` is complete without the rest of the repository. `docs/guides/self-hosting.md` is its guide, and `./sammich.sh` its only command.
- Its Compose project is `sammich-server`, so it never shares data with the development stack `sammich`. `deploy/tests/compare-compose.sh` checks that `app` and `db` have the same settings in both Compose files.
- The network has a fixed subnet: `.1` is the host, `.2` is Tailscale, `.3` to `.127` are free for other proxies. `SAMMICH_TRUSTED_PROXIES` names exactly the proxy. Trusting `.1` is safe only because the app is published on `127.0.0.1`.
- The app itself speaks only HTTP and is published only on `127.0.0.1`. Whatever is in front of it ends HTTPS and must append to or replace `X-Forwarded-For`.
- Everything specific to an installation is in `.env`.
- All containers start again by themselves after a reboot.
- Backups are made every night and copied to a second device. A restore is part of the normal tools and is tested.
- Each backup is a `.dump` from `pg_dump` and a `.rows` file with the number of rows per table at the same moment. The `.dump` gets its name last, so a file with that name is always complete. 14 daily, 8 weekly and 10 other backups are kept. They are not encrypted.
- An update makes a backup first. If the new version does not become healthy, the script prints the command that restores the old version and its data.
- The app image is built from the `Dockerfile` in the root, with the dashboard inside. CI publishes it for each tag `v*` that matches the version in the code. `scripts/send-image.sh` builds an own one and loads it on the server over SSH.

## Security

The app is published only on `127.0.0.1`. A proxy or tunnel in front of it adds HTTPS.

- **Credentials** are described under "Authentication". They are never accepted in URLs.
- **Failed attempts, request size and `Origin`** are limited as described under "Protection against abuse". Forwarded headers are trusted only from configured proxies.
- **Exceptions without authentication:** static dashboard files, `POST /auth/login`, the metadata and the paths below `/oauth/` from "Connecting AI apps", and the health check on the management port, which is never published.
- **The only connection from the app to the internet** is `lookup_barcode`, always to the same address. The input can only change the digits at the end of its path.
- **Logs** contain no bodies, names, barcodes, values, tokens or authorization headers. PostgreSQL adds row data to constraint errors, so:
  - input is validated before writing
  - the JDBC driver runs with `logServerErrorDetail=false`
  - PostgreSQL runs with `log_error_verbosity=terse` and `log_min_error_statement=panic`
  - several loggers of Tomcat, Hibernate and the MCP SDK are limited, see `application.yaml`

## Configuration

Environment variables only. `.env.example` lists all of them without working values. An empty value of `SAMMICH_TIMEZONE`, `SAMMICH_PUBLIC_URL`, `SAMMICH_TRUSTED_PROXIES` or `SAMMICH_ALLOWED_ORIGINS` stops the application; to use the default, leave the variable out.

| Variable | Required | Purpose | From |
|---|---|---|---|
| `SAMMICH_DB_PASSWORD` | yes | PostgreSQL password | task 001 |
| `SAMMICH_HTTP_BIND` | no, `127.0.0.1` | host address the app port is published on | task 001 |
| `SAMMICH_HTTP_PORT` | no, `8080` | host port | task 001 |
| `SAMMICH_TIMEZONE` | no, `Europe/Berlin` | day boundaries. An invalid zone stops the application. | milestone 2 |
| `SAMMICH_APP_MEMORY` | no, `512m` | memory limit of the app container | task 012 |
| `SAMMICH_OWNER_PASSWORD` | yes | dashboard login, at least 12 characters | task 008 |
| `SAMMICH_PUBLIC_URL` | for internet access | public address without a path, for example `https://sammich.example.com`. `http` only for localhost. | task 009 |
| `SAMMICH_TRUSTED_PROXIES` | no | comma-separated IP addresses or CIDR ranges of proxies whose `X-Forwarded-For` is trusted | task 009 |
| `SAMMICH_ALLOWED_ORIGINS` | no | comma-separated origins of other AI apps that run in a browser, see "Protection against abuse" | task 021 |

Only in `deploy/`, see `deploy/.env.example`: `SAMMICH_VERSION` and `SAMMICH_BACKUP_USER` (both required), `SAMMICH_IMAGE`, `SAMMICH_BACKUP_DIR`, `SAMMICH_BACKUP_TIME`, `SAMMICH_NETWORK`, `SAMMICH_TAILSCALE_NAME`, `SAMMICH_TAILSCALE_KEY_FILE`, and `COMPOSE_FILE`, which turns Funnel on. `SAMMICH_HTTP_BIND` does not exist there.
