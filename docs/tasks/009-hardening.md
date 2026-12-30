# Task 009: Prepare for the internet

You are a worker on Sammich, a self-hosted nutrition tracker. Every endpoint requires a credential. This task closes the gaps that matter once the app is reachable from the internet. Task 010 then adds the MCP server.

## 1. Goal and context

Limit guessing, recognise clients behind a proxy, limit the size of requests, and check `Origin` for `/mcp`.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Authentication", "Protection against abuse", "Errors", "Security", "Configuration"
3. `docs/DECISIONS.md`: "Authentication" and "Protection against abuse"
4. `docs/reports/008-authentication.md`, sections "How it works" and "Open problems"
5. The existing code in `backend/src/main/java/sammich/auth/` and its tests

## 2. Scope

You may create or change only:

- `backend/src/main/**` and `backend/src/test/**`, without new migrations or dependencies
- `compose.yaml` and `.env.example`
- `README.md`
- `docs/reports/009-hardening.md`

Build the following.

**Rate limiting**
- As described under "Protection against abuse". The state is kept in memory, with an upper limit of 10,000 addresses. When it is full, the entries that expire first are removed.
- The check and the count are one atomic step, so simultaneous guesses cannot exceed the limit.
- One log line when an address becomes blocked, with the address and nothing else about the request.

**Client address**
- Without `SAMMICH_TRUSTED_PROXIES`, `X-Forwarded-For` is ignored completely.
- With it, the address is found from right to left: trusted proxies are skipped, and the first other address is the client. If the header is missing, malformed, or contains only trusted proxies, the address of the connection counts.
- No other forwarded header is evaluated anywhere in the application.

**Request size**
- At most 64 KB per body, for every path, also without `Content-Length`. More gives `REQUEST_TOO_LARGE`. The credential is still checked first.

**Origin**
- As described under "Protection against abuse", for `/mcp` and everything below it. The endpoint itself does not exist yet, so an allowed request still ends as before.

**Configuration**
- `SAMMICH_PUBLIC_URL` and `SAMMICH_TRUSTED_PROXIES` are optional. An invalid value stops startup with a message that names the variable.
- Both reach the application in Compose. Their absence means "not set".

**Numbers**
- `Numbers` allows 20 digits after the decimal point instead of 10. The check before any arithmetic stays.

**Outdated notes**
- `README.md` and `.env.example` still say that there is no authentication. They should now say that Sammich is in development, has authentication, and should not be exposed permanently before the first release. The section "Development" explains how to set the owner password for `spring-boot:test-run`.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. Limits, names and status codes are binding.
- `CLAUDE.md`, all rules

## 4. Non-goals

- No MCP endpoint, HTTPS, proxy container, tunnel or host-specific setting
- No persistent or distributed rate limiting, CAPTCHA, two-factor login or alerts
- No limit for valid credentials
- No Content Security Policy. It follows with the dashboard.

**Existing tests:** change only cases that fix the old limit of 10 decimals, and name them in the report. `RestTests` may get helpers and a reset of the rate limiter between tests.

## 5. Acceptance criteria

1. `./mvnw verify` passes. Apart from the cases above, the existing 625 tests are unchanged.
2. With a controlled clock, tests show the limit for login and for bearer tokens on both sides: the last allowed failure, the first blocked one, the last blocked second and the first allowed second.
3. Tests show that a valid bearer token and a valid session work from a blocked address, and that a login with the right password from a blocked address gives 429.
4. Tests show that requests without any credential are never counted, that a successful login does not reset the counter, and that failures with tokens and with passwords share one counter.
5. Every 429 has `Retry-After` with the remaining seconds, and the usual error format.
6. A test sends 50 simultaneous logins with wrong passwords. Exactly 10 get 401 and 40 get 429.
7. Tests show that all addresses of one IPv6 /64 network share a counter, that another /64 does not, and that an IPv4 address mapped to IPv6 counts as IPv4.
8. A test fills the limiter with more than 10,000 addresses. Its size stays within the limit.
9. Unit tests cover the client address: no proxy configured with a forged header, one and two proxies, a forged entry left of the real one, several header lines, IPv6, a port in the entry, empty and malformed entries, and only trusted proxies.
10. Tests show bodies of exactly 64 KB and one byte more, with `Content-Length` and chunked, for an endpoint with JSON and for login. Without a credential, a body that is too large gives 401 on protected paths.
11. Tests cover `Origin` for `/mcp`: missing, each allowed one, another one, `null`, a different port, a subdomain, and an allowed address as part of a longer name. They also show that other paths ignore `Origin`.
12. Tests show that an invalid public URL (without `https`, with a path, with a query) and an invalid proxy list stop startup and name the variable, and that `http://localhost` with a port is accepted.
13. Tests show that 0.33333333333333333333 (20 decimals) servings are accepted, 21 decimals are not, and that `1e1000000000` and `1e-1000000000` are still rejected quickly.
14. The log hygiene tests also cover blocked logins, blocked tokens, bodies that are too large and rejected origins.
15. In Compose, 11 wrong logins through `curl` end with a 429, a token created before still works, and the log contains one line about the blocked address.

## 6. Branch and commands

Work in the main checkout on branch `task/009-hardening`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Generate the passwords for your local `.env` yourself and never print them. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/009-hardening.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **How it works:** in at most ten lines, the order of all checks a request passes
3. **For the deployment:** what to set for a proxy in the same Compose network, for a proxy on the host and for a tunnel client, and what happens if it is not set
4. **Test output:** the final lines of `./mvnw verify`
5. **Example:** response of a blocked login, a body that is too large and a rejected origin
6. **Acceptance criteria:** each number with pass or fail and how you checked it
7. **Deviations**
8. **Open problems**, including attacks that remain possible

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `009 done` or `009 blocked: <reason>`.
