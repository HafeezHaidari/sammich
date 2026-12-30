# Report 008: Authentication

Result: done. All 15 acceptance criteria pass. Three decisions need the overseer's attention, see "Deviations" 1 to 3.

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `auth/Permissions.java` | the token column of the REST table, the only place with permissions |
| `auth/SecurityConfiguration.java` | filter chain, firewall, answers for rejected paths |
| `auth/CredentialFilter.java` | makes the valid credential the principal, checks `X-Requested-With` for cookies |
| `auth/RequestCredentials.java` | reads the `Authorization` header or the cookie |
| `auth/SecurityErrors.java` | 401 and 403 of filters in the usual error format |
| `auth/AccessTokenService.java` | creates, lists, checks and revokes tokens and sessions, `last_used_at` |
| `auth/AuthController.java`, `auth/TokenController.java` | the five endpoints |
| `auth/SessionCookie.java`, `auth/Sha256.java` | cookie attributes, hashing |
| `auth/OwnerPassword.java`, `auth/OwnerPasswordCheck.java`, `auth/InvalidOwnerPassword*.java` | password comparison, startup check and its message |
| `auth/Credential.java`, `auth/TokenKind.java` | public, for controllers and MCP |
| `auth/AccessToken.java`, `auth/CreatedToken.java`, `auth/TokenInput.java` | JSON and input |
| `SammichApplication.java` | no generated user |
| `DatabasePasswordCheck.java` | ordered, so it always reports before the owner password |
| `common/ErrorCode.java`, `common/ApiExceptionHandler.java` | `UNAUTHORIZED`, `FORBIDDEN`, header `WWW-Authenticate: Bearer` |
| `common/JsonFields.java` | a constant can be limited to some values |
| `meal/MealController.java`, `meal/MealService.java`, `meal/MealLogQueries.java` | store `access_token_id` |
| `resources/application.yaml` | form filter off, one more Tomcat logger limited |
| `resources/META-INF/spring.factories` | the new startup message |

Tests, below `backend/src/test/java/sammich/`:

| File | Content |
|---|---|
| `RestTests.java`, `TestcontainersConfiguration.java` | authenticated by default, random owner password |
| `auth/AuthTests.java` | base for tests with the real rules |
| `auth/PermissionTests.java` | table of all endpoints, all mappings, same 401, 403, order of checks |
| `auth/CredentialTests.java` | invalid credentials, header for cookies, `last_used_at`, meals |
| `auth/LoginTests.java`, `auth/TokenRestTests.java` | the five endpoints |
| `auth/OwnerPasswordStartupTests.java`, `auth/AuthLogHygieneTests.java` | startup and log |

Other files: `backend/pom.xml`, `compose.yaml`, `.env.example`, `.github/workflows/ci.yml`, `README.md`, `scripts/create-token.sh`.

## How it works

1. `Permissions.isOpen` lets through login, and `GET` and `HEAD` outside of `/api/` and `/mcp`. These need no query.
2. For everything else, `CredentialFilter` takes the bearer token, or the cookie if there is no `Authorization` header, and looks up its hash.
3. A valid cookie on a request that changes something also needs `X-Requested-With: sammich`, otherwise 403.
4. `Permissions.isAllowed` compares method, path and kind with the table. No credential gives 401, anything unlisted 403.
5. Only then does Spring look for a controller and read the body. Controllers get the `Credential` with `@AuthenticationPrincipal`.

**Task 010:** `/mcp` and everything below it already accept only `CLAUDE`, so the endpoint only has to be at that path. Tools must pass the credential's ID to `MealService.log(input, id)`; check that the principal is available on the thread that runs a tool. If Spring AI registers a router function, `PermissionTests.everyMappingNeedsCredentialUnlessListed` fails on purpose until it also covers router functions. The check of `Origin` is still missing.

## Test output

```text
[INFO] Tests run: 625, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  32.937 s
```

533 existing tests and 92 new ones.

## Example

IDs and secrets are invented or shortened.

```text
POST /api/v1/auth/login
{"password": "example password"}

200
Set-Cookie: __Host-sammich_session=sammich_…; Path=/; Max-Age=15552000; Expires=…; Secure; HttpOnly; SameSite=Strict
{"expiresAt":"2027-06-27T18:42:00Z"}
```

```text
POST /api/v1/tokens
Cookie: __Host-sammich_session=sammich_…
X-Requested-With: sammich
{"kind": "WIDGET", "label": "iPhone widget"}

201
{"token":"sammich_…","accessToken":{"id":"7d1f0f0e-2b7c-4f43-8a35-0c6f1c1f9a10","kind":"WIDGET","label":"iPhone widget","createdAt":"2026-12-29T18:43:00Z","lastUsedAt":null,"expiresAt":null}}
```

```text
GET /api/v1/summary/today

401
WWW-Authenticate: Bearer
{"detail":"A valid credential is required.","status":401,"title":"Unauthorized","code":"UNAUTHORIZED"}
```

```text
GET /api/v1/products
Authorization: Bearer sammich_…   (a widget token)

403
{"detail":"This request is not allowed.","status":403,"title":"Forbidden","code":"FORBIDDEN"}
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`. `git diff` shows only the two allowed existing test files. |
| 2 | pass | `PermissionTests.onlyDocumentedKindsMayUseEndpoint`, 17 endpoints with 6 callers each |
| 3 | pass | `everyMappingNeedsCredentialUnlessListed`. In a copy, an added `GET /oops/{id}` and an opened `/targets` both made it fail. |
| 4 | pass | `CredentialTests` |
| 5 | pass | `sameAnswerWithoutCredentialWhateverIsRequested`, 24 requests with the same body, `answersBeforeReadingBody` |
| 6 | pass | `LoginTests.cookieHasAllAttributes`, `logoutEndsSessionAndRemovesCookie` |
| 7 | pass | `CredentialTests.changesWithCookieNeedHeader`, `bearerTokensNeedNoHeaderAndAreStoredWithMeal`. Without the check in a copy, the first one failed. |
| 8 | pass | `LoginTests`. The password of all tests contains non-ASCII characters. |
| 9 | pass | `TokenRestTests.tokenCanBeCreatedUsedListedAndRevoked` |
| 10 | pass | `CredentialTests.lastUseIsWrittenEveryFiveMinutes`, `failureToWriteLastUseDoesNotFailRequest`, and the two tests about meals |
| 11 | pass | `OwnerPasswordStartupTests` |
| 12 | pass | `AuthLogHygieneTests` |
| 13 | pass | By hand, with an owner password containing umlauts, an emoji, `$`, `"` and `\`. The new widget token got 200 for today and 403 for products. `docker compose config` failed without the variable. |
| 14 | pass | The job's commands in order in Bash, without `::add-mask::`. `actionlint` printed nothing. |
| 15 | pass | `shellcheck` from the image printed nothing |

The script also ran with Bash 3.2 on macOS and Bash 5.2 on Debian. A wrapper around `curl` recorded its arguments and environment: no password, session or token. On a terminal, the password is not shown.

Found by the tests and fixed:

- Tomcat logged the content of malformed cookies at level INFO.
- Spring Boot's filter for forms read the body of `PUT`, `PATCH` and `DELETE` before the credential was checked. It is now off, and turning it on in a copy made a test fail.

## Deviations

1. **Existing tests bypass the permissions.** Some of them contradict real ones: an unknown path is 404, `DELETE /products` is 405, a logged meal has no token ID, and requests may not cause extra queries. `RestTests` therefore puts a permissive filter chain in front, only in tests. The new tests in `auth/` run without it.
2. **With a credential, unknown paths and unsupported methods below `/api/` are now 403**, as the task demands. 404 for unknown paths and 405 no longer occur there.
3. **Comments that are now wrong:** `.env.example` still says at `SAMMICH_HTTP_BIND` that there is no authentication, and so does the note at the top of `README.md`. Both are outside of the allowed scope.
4. `/mcp` is already protected, because the architecture document describes its answers together with `/api/`.
5. An empty password is 401, a missing one or one that is not a text is 400.
6. Paths that Spring's firewall rejects, such as `/api//v1`, are 401 without a valid credential and 400 with one. This also applies outside of `/api/`.
7. A request that has the `Authorization` header or the session cookie twice counts as having no valid credential.
8. Other methods than `GET` and `HEAD` outside of `/api/` are 401 or 403, not 405.
9. `MealService.log(input)` without a credential remains, because an existing test calls it. It is visible only in its package.
10. The script warns about `http://` addresses of other computers, but continues.

## Open problems

Attacks and cases that are not covered:

- **Guessing the owner password** is not limited yet. Neither is the size of the login body. Both follow in task 009, so the app must stay on localhost until then.
- **Forged login:** login needs no `X-Requested-With`, but an attacker would need the owner password.
- **Stolen tokens** work until they are revoked, and nothing reports their use from a new place.
- **Sessions are never removed from the table**, only revoked or expired. Each run of the script adds a row.
- **Tomcat answers some requests itself**, before any filter: `TRACE` with 405, and malformed HTTP with 400. This reveals nothing about the data.
- **Owner password in the environment:** whoever can run `docker inspect` can read it.
- **Unicode forms:** the password is compared byte by byte. The same letter in a different Unicode form, for example a composed and a decomposed umlaut, does not match.
- `./mvnw spring-boot:test-run` uses a random owner password unless `SAMMICH_OWNER_PASSWORD` is set. The section "Development" of the README does not mention it.
