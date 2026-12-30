# Report 009: Prepare for the internet

Result: done. All 15 acceptance criteria pass. Deviations 1 and 2 are interpretations that the overseer should confirm.

## Changes

Main code, below `backend/src/main/java/sammich/`:

| File | Content |
|---|---|
| `auth/RateLimiter.java` | counts failures per address, in memory, at most 10,000 addresses |
| `auth/ClientAddress.java` | finds the client address, the only place that reads `X-Forwarded-For` |
| `auth/TrustedProxies.java`, `auth/IpAddress.java` | `SAMMICH_TRUSTED_PROXIES`, strict reading of addresses |
| `auth/AllowedOrigins.java`, `auth/OriginFilter.java` | `SAMMICH_PUBLIC_URL`, check of `Origin` for `/mcp` |
| `auth/BodySizeFilter.java` | 64 KB limit for every path |
| `auth/NetworkSettingsCheck.java` | checks both variables before anything else starts |
| `auth/RequestCredentials.java` | counts invalid tokens and sessions |
| `auth/CredentialFilter.java`, `auth/AuthController.java` | reject logins from blocked addresses, count wrong passwords |
| `auth/SecurityConfiguration.java`, `auth/Permissions.java` | order of the filters, two path checks |
| `common/RateLimitedException.java`, `common/ErrorCode.java`, `common/ApiExceptionHandler.java` | 413, 429 and `Retry-After` |
| `common/Numbers.java` | 20 digits after the decimal point |
| `resources/application.yaml` | `forward-headers-strategy: none` |

Tests, below `backend/src/test/java/sammich/`:

| File | Content |
|---|---|
| `auth/RateLimiterTests.java`, `auth/RateLimitTests.java` | the limit, alone and through HTTP |
| `auth/ClientAddressTests.java`, `auth/ProxyTests.java` | client address, alone and through HTTP |
| `auth/BodySizeTests.java`, `auth/OriginTests.java`, `auth/NetworkSettingsStartupTests.java` | size, origin, startup |
| `auth/AuthLogHygieneTests.java`, `meal/MealRestTests.java` | one new test each |
| `auth/TestRateLimiter.java`, `RestTests.java` | reset between tests, helper for 429 |
| `product/LabelRulesTests.java` | old limit of 10 decimals, see criterion 1 |

Other files: `compose.yaml`, `.env.example`, `README.md`.

## How it works

1. Spring's firewall rejects ambiguous paths. The credential is still looked up and counted: 401, 429, or 400 if it is valid.
2. Login from a blocked address: 429, before the body is read.
3. Protected paths: the credential is looked up. An invalid one is counted and gives 401, or 429 if the address is blocked.
4. A valid cookie on a changing request needs `X-Requested-With`, otherwise 403.
5. Permissions of the kind: 401 without a credential, 403 if not allowed.
6. `/mcp` only: `Origin`, otherwise 403.
7. Body: 413 if it is too large. It is read completely here, up to the limit.
8. Controller. For login, it checks the password and counts a wrong one in one step under a lock.

## For the deployment

In all cases, set `SAMMICH_PUBLIC_URL` to the public address. If it is missing, only the origins of Claude may call `/mcp` from a browser. Nothing else depends on it.

| Setup | `SAMMICH_TRUSTED_PROXIES` |
|---|---|
| Proxy in the same Compose network | The proxy's address in that network. Docker assigns addresses freely, so give the network a fixed subnet and the proxy a fixed address. |
| Proxy on the host | The gateway of the Compose network, because the app sees connections through the published port as coming from there. It was `172.21.0.1` in the test. Fix the subnet, since the gateway otherwise changes. |
| Tunnel client | Like a proxy, depending on whether it runs in the network or on the host. It must send `X-Forwarded-For` with the client's address. Other headers, such as `CF-Connecting-IP`, are ignored. |

- **Not set:** all clients behind the proxy share one counter. Tokens and sessions keep working, but ten failures by a stranger block the owner's login for up to 15 minutes, again and again.
- **To check the setting:** cause ten failed logins from outside. The log line must show the public address of the client, not the one of the proxy.
- **Trusting the gateway is safe only while `SAMMICH_HTTP_BIND` stays `127.0.0.1`.** Otherwise, depending on how Docker forwards ports, clients can connect directly with the gateway's address and forge theirs.
- The proxy must append to `X-Forwarded-For` or replace it. If it passes on the client's header unchanged, clients can choose their address.

## Test output

```text
[INFO] Tests run: 776, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  36.475 s
```

625 existing tests and 151 new ones.

## Example

From the Compose stack, shortened by the headers that every response has.

Blocked login:

```text
HTTP/1.1 429
Retry-After: 900
Content-Type: application/problem+json

{"detail":"Too many failed attempts. Try again later.","status":429,"title":"Too Many Requests","code":"RATE_LIMITED"}
```

Body with 65,537 bytes:

```text
HTTP/1.1 413
Content-Type: application/problem+json

{"detail":"The request body has more than 65536 bytes.","status":413,"title":"Content Too Large","code":"REQUEST_TOO_LARGE"}
```

`POST /mcp` with a valid token and `Origin: https://example.com`:

```text
HTTP/1.1 403
Content-Type: application/problem+json

{"detail":"This request is not allowed.","status":403,"title":"Forbidden","code":"FORBIDDEN"}
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`. The only changed cases are in `LabelRulesTests`: the message in `TOO_MANY_DIGITS`, and in `limitsDigits` the value with 11 decimals, which now has 21. |
| 2 | pass | `RateLimitTests.blocksAfterTenFailuresUntil15MinutesAfterFirst` for password, token, session and a path the firewall rejects |
| 3 | pass | `validCredentialsWorkFromBlockedAddress`, `everyLoginFromBlockedAddressIsRejected` |
| 4 | pass | `requestsWithoutCredentialAreNotCounted`, `successfulLoginDoesNotResetCounter`, `passwordsAndTokensShareCounter` |
| 5 | pass | `RestTests.assertRateLimited` checks format and exact seconds of nearly every 429 in the tests |
| 6 | pass | `simultaneousLoginsDoNotExceedLimit`. It also passed without the lock in a copy, so `RateLimiterTests.simultaneousFailuresDoNotExceedLimit` uses a slow check. That one fails without the lock. |
| 7 | pass | `ProxyTests.addressesOfOneIpv6NetworkShareCounter`, `clientsBehindProxyHaveTheirOwnCounters`, `ClientAddressTests` |
| 8 | pass | `RateLimiterTests.sizeIsLimitedAndFirstToExpireIsRemoved`, 15,001 addresses |
| 9 | pass | `ClientAddressTests` |
| 10 | pass | `BodySizeTests`. Without the limit for chunked bodies in a copy, three tests failed. |
| 11 | pass | `OriginTests`, `ProxyTests.publicAddressIsAllowedOrigin` |
| 12 | pass | `NetworkSettingsStartupTests` |
| 13 | pass | `MealRestTests.limitsServingsTo20Decimals`, `LabelRulesTests.limitsDigits` |
| 14 | pass | `AuthLogHygieneTests.rejectedRequestsLeaveNothingButAddressInLog` |
| 15 | pass | By hand: ten 401, then 429. The widget token created before got 200, and the log had one line about the address. With the gateway as trusted proxy, two forwarded addresses had separate counters. The stack, its volume and `.env` were removed. |

`forward-headers-strategy: none` matters: on Kubernetes and some other platforms, Spring Boot trusts forwarded headers by default. `RateLimitTests` runs with such a platform, and failed without the setting in a copy.

## Deviations

1. **An `Authorization` header without a bearer token is not counted**, for example `Basic …` or `Bearer` alone. It contains no token that could be guessed and causes no query. The existing `CredentialTests.malformedAuthorizationIsInvalid` sends 15 malformed headers in a row and needs this. An empty session cookie is not counted either. The answer stays 401.
2. **An empty value of either variable stops startup**, as for `SAMMICH_TIMEZONE`. `.env.example` therefore contains both commented out.
3. A slash at the end of the public URL counts as a path. `http` is accepted only for the name `localhost`, not for `127.0.0.1`.
4. A range must start with its first address: `10.0.0.1/8` stops startup, because it is probably a typing error.
5. A port in `X-Forwarded-For` is removed. An empty entry counts as malformed. Entries left of the client address are never looked at, so a malformed one there changes nothing.
6. Bodies are read into memory before the controller runs, at most 64 KB each. A body that breaks off or has malformed chunks now gives 400.
7. A path the firewall rejects gives 400 with a valid credential, even if the body is too large. The body is not read.
8. The log line contains the /64 network for IPv6, because that is what is blocked.

## Open problems

Attacks that remain possible:

- **Guessing from many addresses.** Each address has 10 attempts per window, and up to 20 within a short time around the end of one. The protection is a long password.
- **Forgetting a block early.** Whoever controls more than 10,000 addresses can push entries out of the limiter. A restart also clears it.
- **Blocking the owner's login** from the same address, for example in a shared network or behind mobile carriers that share addresses.
- **Slow requests and floods.** Nothing limits the number of connections or valid requests. A proxy can.

Other points:

- **Own clients can block the login at home.** A widget with a revoked token, or a dashboard that sends many requests with an expired session, counts as failures. The dashboard should stop after the first 401.
- **Task 010:** the body is already buffered when `/mcp` gets it. Whether Claude's servers send `Origin` is still unknown.
- **Very large bodies:** Tomcat closes the connection if a client keeps sending more than about 2 MB after the 413, so some clients may see a broken connection instead of the answer.
