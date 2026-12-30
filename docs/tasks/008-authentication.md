# Task 008: Authentication

You are a worker on Sammich, a self-hosted nutrition tracker. The REST API is complete but open to everyone who can reach it. Until now it listens only on localhost.

## 1. Goal and context

Every endpoint requires a valid credential with the right permission. The owner logs in with a password and creates separate, revocable tokens for Claude, Shortcuts and the widget. Task 009 adds rate limiting and protection behind a proxy, task 010 the MCP server.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Data model" (`access_token`, `meal_log`), "REST API" with its token column, "Authentication", "Errors", "Security", "Configuration"
3. `docs/DECISIONS.md`: "MCP and authentication" and "Authentication"
4. `docs/reports/004-products.md`, section "Patterns"
5. The existing code in `backend/src/main/java/sammich/common/` and `backend/src/test/java/sammich/`

## 2. Scope

You may create or change only:

- `backend/pom.xml`, only to add `spring-boot-starter-security` and its test starter
- `backend/src/main/**` and `backend/src/test/**`, without new migrations
- `compose.yaml` and `.env.example`, only for `SAMMICH_OWNER_PASSWORD`
- `.github/workflows/ci.yml`, only so that the generated `.env` contains the new variable
- `README.md`, sections "Start" and a new short section "Access"
- `scripts/create-token.sh`
- `docs/reports/008-authentication.md`

Build the following.

**Owner password**
- `SAMMICH_OWNER_PASSWORD` is required and has at least 12 characters. Otherwise startup stops with a message that names the variable, never its value. Compose also refuses to start without it.

**Credentials**
- Bearer tokens and the session cookie, as described under "Authentication" in the architecture document.
- Only SHA-256 hashes are stored. Comparisons of secrets take constant time.
- `last_used_at` is written at most every 5 minutes per token, and a failure to write it does not fail the request.

**Permissions**
- The token column of the REST table, in one place in the code. Anything below `/api/` that is not listed there is forbidden for everyone.
- The check comes before the body is read and before the application reveals whether something exists.

**Endpoints**
- `POST /auth/login`, `POST /auth/logout`, `GET /tokens`, `POST /tokens`, `DELETE /tokens/{id}`

**Log calls**
- `meal_log.access_token_id` holds the credential that logged the meal.

**Script**
- `scripts/create-token.sh <kind> <label>` asks for the password without showing it, logs in, creates the token, logs out and prints only the token. The password never appears in arguments, environment, files or output. `SAMMICH_URL` changes the address, default `http://127.0.0.1:8080`. It works with the Bash and tools that macOS and common Linux systems ship, plus `curl`.

**What must not come with Spring Security**
- No generated user or password, login page, Basic authentication, server-side HTTP session or redirect.
- The health check on the management port keeps working without a credential.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. Names, status codes and permissions are binding.
- `CLAUDE.md`, all rules

## 4. Non-goals

- No rate limiting, forwarded headers, size limit for requests or check of `Origin`. They follow in task 009.
- No MCP endpoint. `/mcp` does not exist yet.
- No OAuth, user accounts, password change through the API or configurable permissions
- No dashboard

**Existing tests:** `RestTests` and `TestcontainersConfiguration` may change, so that requests are authenticated by default. No other existing test file changes.

## 5. Acceptance criteria

1. `./mvnw verify` passes. Apart from the two files above, the existing 533 tests are unchanged.
2. A test calls every REST endpoint with every kind of credential, with none and with an invalid one, and compares the status with the architecture document. The expected table is written out in the test.
3. A test reads all registered request mappings of the application and fails if one is reachable without a credential and is not on the list of exceptions. A mapping added later therefore cannot be open by accident.
4. Tests show that revoked, expired, unknown, malformed and empty credentials give 401, and that an invalid bearer token is not rescued by a valid cookie. A session does not work as a bearer token, and another token does not work as a cookie.
5. Without a valid credential, an unknown path below `/api/`, an unsupported method, malformed JSON, and an existing and a missing product all give the same 401.
6. Tests check all attributes of the cookie, its removal at logout, and that the old value no longer works afterwards.
7. Tests show that requests that change something and use the cookie need the additional header, and that bearer tokens do not.
8. Tests cover login with the right password, a wrong one, an empty one, one with non-ASCII characters, and a body that is not valid.
9. A test creates a token, uses it, finds it in the list without its value, revokes it and gets 401. The value appears only in the response that creates it, and the database contains only its hash.
10. Tests show the 5-minute rule for `last_used_at` with a controlled clock, and that the token's ID is stored with a logged meal.
11. Tests show that startup fails for a missing, blank and too short owner password, and that no value appears in the output.
12. The log hygiene tests also cover failed logins, invalid tokens and failed token creation. No password and no token appears in the log.
13. In Compose, the stack becomes healthy, a request without a credential gets 401, and `scripts/create-token.sh` creates a working token. `docker compose config` fails without the new variable.
14. The `stack` job's commands, run locally in order, succeed. `actionlint` reports nothing.
15. `shellcheck` reports nothing for the script. It is part of the image `rhysd/actionlint:1.7.12`.

## 6. Branch and commands

Work in the main checkout on branch `task/008-authentication`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

```bash
docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:1.7.12 -color
```

Generate the passwords for your local `.env` yourself and never print them. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/008-authentication.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **How it works:** in at most ten lines, the path of a request through authentication and permissions, and what task 010 must do to protect `/mcp`
3. **Test output:** the final lines of `./mvnw verify`
4. **Example:** request and response for login, creating a token, a request without a credential and one without permission, with invented or shortened secrets
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Deviations**
7. **Open problems**, including attacks you considered and did not cover

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `008 done` or `008 blocked: <reason>`.
