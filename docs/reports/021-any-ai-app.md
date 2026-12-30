# Report 021: Connect any AI app, server part

The server part works: the official TypeScript SDK and the MCP Inspector connect with nothing but the address and use every tool. No real app of a provider was tested. Three things need a decision of the overseer:

1. **Gemini will probably be refused.** Users report that it registers with six addresses, and Google's page lists six. The contract allows five. I kept five, see "Open problems".
2. **Strangers can block new connections for a day** by registering 100 apps from 10 addresses. This follows from the contract. Connected apps are not affected.
3. **`docs/ARCHITECTURE.md` needs the new tables** and a few details, see "For the architecture document". I may not change it.

## Changes

**`backend/src/main/java/sammich/auth/`**

| File | Content |
|---|---|
| `OAuthController` | metadata, registration, `GET /oauth/authorize`, `POST /oauth/token`, and errors in the format of the standard |
| `ConnectionController` | `/api/v1/connections/{id}`: what is asked for, and the decision |
| `OAuthApps` | registers and recognises apps, limits, cleaning up |
| `OAuthConnections` | request, decision, code, and exchange |
| `RedirectAddress` | which addresses are allowed, and how they are compared |
| `OAuthAddresses` | the public addresses, only from `SAMMICH_PUBLIC_URL` |
| `OAuthParameters`, `OAuthApp`, `OAuthException`, `Secrets` | reading forms, the registered app, errors, random values and hashes |
| `AccessTokenService` | tokens for apps, valid for 365 days |
| `Permissions` | `POST /oauth/register` and `/oauth/token` are open, `/api/v1/connections/{id}` needs a session. Everything else stays closed. |
| `AllowedOrigins`, `NetworkSettingsCheck` | ChatGPT, Gemini and `SAMMICH_ALLOWED_ORIGINS`. An invalid value stops the start. |
| `RateLimiter` | can also count something else, here registrations |
| `SecurityErrors`, `common/UnauthorizedException` | the header of the 401 of `/mcp` |

**Others**

| File | Content |
|---|---|
| `db/migration/V2__add_oauth.sql` | tables `oauth_app`, `oauth_request`, `oauth_code` |
| `mcp/McpConfiguration` | `Accept` is read generously |
| `mcp/InputSchema` and six tools | only keywords that all providers accept, limits in the descriptions |
| `application.yaml` | more loggers are limited, see "Logs" |
| `compose.yaml`, `deploy/compose.yaml`, both `.env.example` | `SAMMICH_ALLOWED_ORIGINS` |
| `docs/guides/connect-ai-apps.md` | the guide |

No dependency was added.

## Which app connects how

All pages were read on 2026-12-30. They show no date of their own.

| App | Way | Source | Tested |
|---|---|---|---|
| ChatGPT | OAuth, registers itself | [auth](https://developers.openai.com/plugins/build/auth), [help](https://help.openai.com/en/articles/12584461-developer-mode-and-mcp-apps-in-chatgpt) | its addresses and methods in `OAuthFlowTests`, not the app |
| Gemini | OAuth, registers itself, with a secret and without `resource` | [OAuth](https://developers.google.com/connected-apps/mcp/oauth), [parameters](https://developers.google.com/identity/account-linking/your-api-reference), [help](https://support.google.com/gemini/answer/17209137?hl=en) | one address per app in `OAuthFlowTests`, not the app. **Six addresses are refused.** |
| Mistral | token, or OAuth | [connectors](https://docs.mistral.ai/vibe/work/web/connectors/mcp-connectors) | its three `curl` examples against the stack, not the app. It documents no redirect address. |
| Claude, web and apps | token, or OAuth | [authentication](https://claude.com/docs/connectors/building/authentication) | OAuth in `OAuthFlowTests`. The way with a token was tested by the user in task 013. |
| Claude Code | OAuth, any port of `localhost` | same page | in `OAuthFlowTests`, not the app |
| MCP TypeScript SDK 1.32.3 | both | npm | **yes**, all 9 tools with each way |
| MCP Inspector 2.21.0 | both | npm | **yes**, all 9 tools with OAuth, 1 tool and the list with a token |
| LM Studio | token | [MCP](https://lmstudio.ai/docs/app/mcp) | no |

**Sequence of the SDK**, as seen by the proxy (the Inspector sends the same, but does not repeat the discovery before the exchange):

```text
POST /mcp initialize                              -> 401
GET  /.well-known/oauth-protected-resource/mcp    -> 200
GET  /.well-known/oauth-authorization-server      -> 200
POST /oauth/register                              -> 201
GET  /oauth/authorize                             -> 302
POST /api/v1/auth/login                           -> 200   (the owner)
GET  /api/v1/connections/{id}                     -> 200   (the owner)
POST /api/v1/connections/{id}                     -> 200   (the owner)
GET  /.well-known/oauth-protected-resource/mcp    -> 200
GET  /.well-known/oauth-authorization-server      -> 200
POST /oauth/token                                 -> 200
POST /mcp initialize                              -> 200
POST /mcp notifications/initialized               -> 202
GET  /mcp                                         -> 405   (no SSE, as intended)
POST /mcp tools/list, then tools/call of 9 tools  -> 200 each
```

With a fixed token, it starts at the second `initialize`. The SDK was run with each of the three methods for the secret.

### Metadata

| Field | Who needs it | Value |
|---|---|---|
| **Resource** (RFC 9728) | | |
| `resource` | MCP, OpenAI, Claude (exactly the entered address) | public address with `/mcp` |
| `authorization_servers` | MCP, OpenAI, Claude (uses the first) | the issuer |
| `scopes_supported` | OpenAI (optional), Claude | `["diary"]` |
| `bearer_methods_supported`, `resource_name` | nobody, optional | `["header"]`, `Sammich` |
| **Server** (RFC 8414) | | |
| `issuer` | MCP, OpenAI (same text as above) | public address |
| `authorization_endpoint`, `token_endpoint` | all | `/oauth/authorize`, `/oauth/token` |
| `registration_endpoint` | Google (demanded), Mistral, OpenAI, Claude | `/oauth/register` |
| `response_types_supported` | Google (must contain `code`), RFC 8414 | `["code"]` |
| `grant_types_supported` | Google (recommended) | `["authorization_code"]` |
| `code_challenge_methods_supported` | MCP, OpenAI, Claude, Google with PKCE | `["S256"]` |
| `token_endpoint_auth_methods_supported` | OpenAI | `none`, `client_secret_post`, `client_secret_basic` |
| `scopes_supported` | Google if scopes are used, OpenAI | `["diary"]` |
| `authorization_response_iss_parameter_supported` | MCP 2026-07-28, OpenAI (for its fixed redirect address) | `true` |
| `response_modes_supported` | nobody, optional | `["query"]` |

Google and OpenAI recommend refresh tokens, and Google's older page for linking accounts even demands one. They were decided against.

## Threats

| Attack | Protection | Test |
|---|---|---|
| another redirect address: host, case, port, path, query, user name, `..`, encoded parts | comparison of the exact text. Only plain ASCII addresses are read at all. | `OAuthAttackTests.otherAddressIsNeverRedirectedTo` (34 addresses), `RedirectAddressTests` |
| loopback: another path or host with the free port | only the port may differ | `onlyPortOfThisDeviceMayDiffer` |
| `javascript:`, `data:`, `http` to another host | refused at the registration | `unsafeAddressesCannotBeRegistered` |
| unknown app, repeated `client_id` or `redirect_uri` | 400 without a redirect | `unknownAppIsNeverRedirected`, `repeatedTargetIsNeverRedirectedTo` |
| missing or repeated parameters, no challenge, `plain`, another `resource` | error to the registered address with `state` and `iss` | `otherErrorsGoToTheApp` (19 cases) |
| extra parameters or headers through `state` | encoded | `stateCannotAddParametersOrHeaders` |
| code used twice | 400, and the token of the first use is revoked, also months later | `secondUseOfCodeRevokesItsToken` |
| two exchanges at once | lock on the code: one token | `simultaneousExchangesGiveOneToken` |
| code too late, for another app or address, wrong or missing `code_verifier` | 400. The right app can still use the code. | `codeIsValidFor60Seconds`, `codeBelongsToItsRequest` |
| wrong, missing or additional secret | 401, compared as hashes | `secretMustBeRightAndSentOnce` |
| code or secret in the address | only the body is read | `credentialsInAddressAreIgnored` |
| agreeing without a session, without `X-Requested-With`, with another kind of token, twice, too late, unknown | 401, 403, 404 | `onlyOwnerDecides`, `requestsThatDoNotExistOrEndedCannotBeAllowed`, `simultaneousDecisionsGiveOneCode` |
| misleading names | control and invisible characters are refused, HTML stays text, and the host is given separately and is never cut from the label | `invalidMetadataCannotBeRegistered`, `htmlInNameStaysText`, `labelKeepsHost` |
| flood of registrations | 10 per address and hour, 100 waiting apps | `OAuthLimitTests` |
| flood of requests of one app | only its 10 newest are kept | `appHasOnlyItsNewestRequests` |
| guessing codes and secrets | counted as failed attempts | `failedExchangesCountAsFailedAttempts` |
| forged `Host` or `X-Forwarded-Host` | addresses come only from the settings | `describesServer` |
| other ways in: other grants, `prompt=none`, other paths and methods | do not exist | `otherGrantsDoNotExist`, `ownerDecidesEveryTime`, `nothingElseIsOpen`, `PermissionTests` |
| **a long address stops the check with a stack overflow** | pattern without recursion | `longAddressNeedsLittleStack` |
| **deadlock between cleaning up and registering** | same order everywhere | `registrationsAndRequestsCleanUpAtTheSameTime` |

The last two were errors in my first version. The flood against the container and a review found them. Both tests fail with the old code.

**What remains:** an attacker can register an own address and then send people to it through a link to `/oauth/authorize` with an error in it (open redirect). The contract demands redirects for errors, and [RFC 9700](https://www.rfc-editor.org/rfc/rfc9700) describes this risk. No access is given.

### Logs

With `DEBUG`, Spring wrote queries, codes and whole access tokens. These loggers are now limited to `INFO` by name, also if somebody sets `DEBUG` for everything: `org.springframework.web`, `org.springframework.security.web`, `org.apache.coyote`, `org.postgresql` and `StatementCreatorUtils`. The container also showed an older leak: Hibernate wrote whole products, so `org.hibernate.orm.core` is limited too. This was checked with `OAuthLogHygieneTests` and by searching the log of a container with `DEBUG`. `TRACE` was not checked.

## Changed schemas and existing tests

**Schemas**

| Keyword | Reason | Now |
|---|---|---|
| `minimum`, `maximum`, `maxItems` | [Anthropic](https://platform.claude.com/docs/en/build-with-claude/structured-outputs/schema-rules) answers 400 for strict tools | in the description: "From 1 to 20." |
| `exclusiveMinimum` | not in Google's [list of fields](https://ai.google.dev/api/caching#Schema), and a limit for numbers, which Anthropic refuses | "Greater than 0." |
| `format` (`uuid`, `date`) | OpenAI does not support it for fine-tuned models, and Google's examples name only dates and times. The task names it. | "A UUID.", or the format that was already described |

Kept: `type`, `description`, `properties`, `required`, `additionalProperties`, `items`, `enum`, `minLength`, `maxLength`, and `minItems` with 1. Anthropic accepts all of them, OpenAI too except for limits of length and number with fine-tuned models, and Google names all of them for `parametersJsonSchema` or in its list. **Mistral documents no keywords**, its API takes any object. `ToolListTests` now fails for any other keyword. The checks of the server did not change.

**Existing tests**

| Test | Change | Reason |
|---|---|---|
| `OriginTests`, `ProxyTests`, `PermissionTests.mcpAcceptsOnlyClaude` | an allowed request without `Accept` ends with 400 for its body `{}` instead of 406 | `Accept` |
| `OriginTests`, `ProxyTests` | new allowed and refused origins | `Origin` |
| `McpProtocolTests` | cases for `Accept`: two that were 406 are now 200, seven are new. The test has a new name. | `Accept` |
| `mcp-tools.json`, `ToolListTests` | new schemas, list of keywords | schemas |
| `NetworkSettingsStartupTests` | cases for the new variable | `Origin` |
| `PermissionTests` | six open endpoints and two for sessions are listed | new endpoints. The test exists to notice them. |
| `DatabaseSchemaTests` | three tables | the migration |

The last two are not among the reasons that criterion 1 allows. They list every endpoint and table, so no version of this task could leave them unchanged. No check was removed.

## Test output

```text
./mvnw verify
[INFO] Tests run: 1362, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  01:43 min
```

```text
deploy/tests/compare-compose.sh: app and db have only the intended differences, exit 0
shellcheck (koalaman/shellcheck:stable, all *.sh): no output, exit 0
```

**Load**, `scripts/load-test.py load`: 1200 of 1200 calls succeeded. Memory of the app (`anon`) after two runs, four fresh starts, beside `main` with the same data:

| Round | 1 | 2 | 3 | 4 |
|---|---|---|---|---|
| `main` | 368 MB | 367 MB | 367 MB | 370 MB |
| this branch | 371 MB | 368 MB | 368 MB | 370 MB |

After only one run, the values vary by more than 50 MB in both, because the heap is still growing.

**Flood** of 24,000 requests to the OAuth endpoints on 40 connections, with addresses of 1,900 and `state` of 3,000 characters: no error 500. The app grew from 289 to 310 MB, which is less than it needs under the load above. The tables had 105 apps and 550 requests, 1.9 MB.

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | pass, with the note above | `./mvnw verify` |
| 2 | pass | SDK and Inspector against the stack behind an HTTPS proxy |
| 3 | pass | table above, `OAuthFlowTests.describesServer`, `describesResource` |
| 4 | **partly** | `providersConnect` with 9 cases. The pages have no complete example requests, so the fields come from their descriptions. The address of Mistral is not documented, the one in the test is an assumption. Six addresses at once, as Gemini reportedly sends, are refused by the contract. |
| 5 | pass | see "Threats" |
| 6 | pass | `OAuthAttackTests` |
| 7 | pass | `simultaneousExchangesGiveOneToken`, `secondUseOfCodeRevokesItsToken`. A second exchange at the same moment is also a second use, so the one token is then revoked. |
| 8 | pass | `OAuthLimitTests` with 10,000 registrations from different addresses |
| 9 | pass | `tokenIsListedLimitedAndCanBeRevoked` |
| 10 | pass | `OAuthDisabledTests`, also with the dashboard |
| 11 | pass | `OAuthLogHygieneTests` with `INFO` and `DEBUG`, `onlyHashesAreStored`, log of the container |
| 12 | pass | at most 3 MB more, table above. `MigrationTests` updates a database with data of version 1. |
| 13 | pass | `McpProtocolTests.answersWithJsonUnlessItIsExcluded`, `acceptMayBeMissing` |
| 14 | pass | output above |

## For the page `/connect`

The browser arrives at `/connect?request=<id>`. The ID is not secret, but only the owner can use it.

1. **Log in first** if there is no session. Keep the address with its query. The cookie is `SameSite=Strict`, which is no problem: the page itself loads without it, and its own requests send it.
2. **`GET /api/v1/connections/{id}`** gives 200:

   ```json
   {
     "id": "f4bc8fc7-d7f2-4c7f-964d-79961efe6c3a",
     "name": "Example App",
     "host": "app.example.org",
     "thisDevice": false,
     "scope": "diary",
     "expiresAt": "2026-12-29T18:52:00Z"
   }
   ```

   - `name` can be null, has at most 100 characters, and **proves nothing**. It can contain HTML and must be shown as text.
   - `host` is where the access goes. Show it more prominently. It has no port and is always ASCII, so foreign letters look like `xn--…`.
   - `thisDevice` is true for `localhost`, `127.0.0.1` and `[::1]`. MCP recommends an extra warning, because any program on the device can be behind it.

3. **`POST /api/v1/connections/{id}`** with `{"allow": true}` or `{"allow": false}` and `X-Requested-With: sammich` gives 200 in both cases:

   ```json
   {"redirectTo": "https://app.example.org/callback?code=…&state=…&iss=https%3A%2F%2Fsammich.example.com"}
   ```

   - **Go there at once** with `location.replace(…)`. The code is valid for 60 seconds. Never show, store or log this address.
   - **No HTML form and no `fetch` for that step.** The policy `form-action 'self'` blocks forms that lead to another website. A user of Gemini had exactly this problem.

| Answer | Meaning |
|---|---|
| 401 | log in, then continue |
| 404 | expired after 10 minutes, already decided, unknown, or OAuth is off. The app has to start again. |
| 400 | the ID is not a UUID, or the body is wrong |
| no answer to the `POST` | the decision may be stored, but its code is lost. Do not repeat it: the app has to start again. |

Errors before this page, such as an unknown app, are JSON (`problem+json`) in the browser. A readable page would be nicer.

## For the architecture document

- **Tables:** `oauth_app` (`id`, `name` null, `secret_hash` null, `redirect_uris` 1 to 5, `created_at`, `connected_at` null), `oauth_request` (`id`, `app_id`, `redirect_uri`, `state` null, `code_challenge`, `resource`, `created_at`, `expires_at`), `oauth_code` (`code_hash`, `app_id`, `redirect_uri`, `code_challenge`, `resource`, `expires_at`, `access_token_id` null). A used code stays as long as its token is valid.
- **Configuration:** `SAMMICH_ALLOWED_ORIGINS`, optional. An empty value stops the start.
- **Errors** of `/oauth/register` and `/oauth/token` are `{"error": "…", "error_description": "…"}`, as the standard demands. Limits are 429 or 503 with `Retry-After`.
- **Security:** the exceptions without a login now also include the OAuth endpoints.

## Deviations

- **`resource` may be missing**, because Google does not send it. There is only one, so nothing is unclear. A wrong one is refused.
- **Other scopes are ignored** instead of refused. The app always gets `diary`, and the answer says so, as [RFC 6749](https://www.rfc-editor.org/rfc/rfc6749#section-3.3) allows. Google's page names `openid, profile, email` as an example.
- **Apps can have a secret** (`client_secret_post`, `client_secret_basic`), because Google uses one. Without `token_endpoint_auth_method`, the standard demands it.
- **The contract does not say what happens when 100 apps wait.** New ones get 503 with `Retry-After` of one day.
- **An app keeps only its 10 newest requests.** Otherwise, one app could fill the table.
- **A blocked address can still use a valid code**, like a valid token.
- **`oauth_code.access_token_id` has no foreign key**, because tests outside of the scope empty `access_token` alone. Tokens are never deleted.
- **More loggers than OAuth needs** are limited, see "Logs".
- `./mvnw` ran with `-o`, because all dependencies were already there.

## Open problems

1. **Gemini and the limit of five addresses.** [A user](https://discuss.ai.google.dev/t/gemini-app-spark-custom-apps-mcp-oauth-never-exchanges-the-code-cannot-complete-request-on-oauth-redirect-googleusercontent-com/186405) saw "6 redirect_uris", and Google's page lists six addresses. Google has not confirmed it. If the contract allows 10, change `MAX_REDIRECT_URIS` in `OAuthController`, and the constraint `oauth_app_redirect_uris_count` before the migration is merged. I recommend that. The same thread reports failures at Google for which nobody found a cause.
2. **100 registrations from 10 addresses block new connections for a day.** Removing the oldest waiting app without an open request instead of refusing would make this much harder.
3. **Failed exchanges are counted per address**, and all users of ChatGPT or Claude share the addresses of their provider. Because valid codes always work, this blocks nobody from connecting.
4. **Dynamic registration is deprecated** in MCP 2026-07-28 and stays for at least 12 months. Metadata documents will be needed one day.
5. **No real app was tested.** ChatGPT names only business plans for custom servers, Gemini only users in the USA.
6. **CORS is missing**, so `SAMMICH_ALLOWED_ORIGINS` alone does not let an app in a browser read the answers. The guide says so.
