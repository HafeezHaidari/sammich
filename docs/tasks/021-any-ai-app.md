# Task 021: Connect any AI app, server part

You are a worker on Sammich, a self-hosted nutrition tracker. So far, it was made for Claude. This task lets every AI app connect that speaks MCP, such as ChatGPT, Gemini, Mistral or local ones.

## 1. Goal and context

Sammich calls no AI model. It is an MCP server, and the app of the user calls its tools. Two things keep other apps out: some offer only OAuth and no field for a token, and the server refuses headers that are harmless. This task adds an OAuth login that is part of Sammich, and removes the other obstacles. The page on which the owner agrees is a later task; here, it is only an API.

**This is the most security-critical part of the project.** It gives strangers on the internet an endpoint without a login. Every rule in the contract is there for a known attack.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Connecting AI apps" (the contract of this task), "MCP tools", "Authentication", "Protection against abuse", "Errors"
3. `docs/DECISIONS.md`: "Any AI model"
4. The [MCP specification on authorization](https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization.md) with its pages on discovery, client registration and security, and the same for [2025-11-25](https://modelcontextprotocol.io/specification/2025-11-25/basic/authorization.md)
5. The [OAuth 2.0 Security Best Current Practice](https://www.rfc-editor.org/rfc/rfc9700)
6. What the providers demand: the five links in `docs/DECISIONS.md`. Add `.md` to those of OpenAI, Mistral, Claude and Google to get plain text.
7. `backend/src/main/java/sammich/auth/` and `sammich/mcp/`, with their tests

## 2. Scope

You may create or change only:

- `backend/**`
- `compose.yaml`, `deploy/compose.yaml`, `deploy/.env.example`, `.env.example`: only for `SAMMICH_ALLOWED_ORIGINS`
- `docs/guides/connect-ai-apps.md`
- `docs/reports/021-any-ai-app.md`

Another worker changes `dashboard/` and `clients/` at the same time. Do not touch them.

Build the following.

- **OAuth** as described under "Connecting AI apps", with a new migration for apps, requests and codes
- **`/mcp`:** `Accept`, `Origin` and `SAMMICH_ALLOWED_ORIGINS`, and the header of the 401
- **Input schemas:** compare every keyword with what OpenAI, Google, Mistral and Anthropic document for tools. Remove or replace what one of them refuses, for example `format` or `exclusiveMinimum`, and put the information into the description. The checks of the server stay as strict as they are.
- **Guide** `connect-ai-apps.md`: how to connect ChatGPT, Gemini, Mistral, Claude, and any other app, with either way, and what to do about local models. Take buttons and requirements such as plans, regions and age from the official pages, with a link and the date. Say clearly what was not tested. The part about OAuth says that the page for agreeing comes with a later version.

Until the page `/connect` exists, `GET /oauth/authorize` redirects to an address that shows the 404 page. That is expected.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above
- `CLAUDE.md`, all rules. The endpoints without a login are the exceptions that the architecture lists. Nothing else becomes open: `Permissions` stays closed for everything that is not named.
- The kind of the token stays `CLAUDE` here. It is renamed later.

## 4. Non-goals

- No page in the dashboard, no renaming of kinds, no change of texts there
- No metadata documents of apps, no refresh tokens, no other grants, no OpenID Connect, no login with other providers
- No CORS, no SSE, no protocol version 2026-07-28
- No new dependency at runtime. For tests, the official MCP client that is already part of Spring AI may be used, and tools outside of the repository.

## 5. Acceptance criteria

1. `./mvnw verify` passes. Existing tests change only for `Accept`, `Origin`, the header of the 401 and the schemas. The report lists each with its reason.
2. **From outside:** the official TypeScript SDK of MCP and the MCP Inspector connect to a throwaway stack with nothing but the address: discovery, registration, agreement through the API, exchange, `tools/list`, and one call of every tool. The same with the fixed token. The report shows the versions and the sequence of requests with their status, without secrets.
3. The metadata contains every field that OpenAI, Google, Mistral, Anthropic and the specification demand. The report has a table: field, who needs it, value.
4. The registration, authorization and token requests that the providers document as examples, with their redirect addresses, work in tests.
5. **Attacks**, each with a test: another redirect address, also with other case, port, path, query, user name, `..` or an encoded part; a code used twice, too late, by another app, for another address, with a wrong, missing or `plain` challenge; another `resource`; a missing or repeated parameter; agreeing without a session, without `X-Requested-With`, twice, too late, or for a request that does not exist; HTML and control characters in the name of the app; addresses with `javascript:`, `data:` and `http` to another host.
6. An invalid app or address never leads to a redirect. All other errors go to the registered address with `error`, `state` and `iss`.
7. Two exchanges at the same moment give one token. A second use of a code revokes the token it gave.
8. The limits work with the address of the client behind the trusted proxy. 10,000 registrations neither fill the table nor block an app that is already connected. Cleaning up needs no separate job.
9. After agreeing, the token is in `GET /api/v1/tokens` with name and host, can be revoked there, and then gets a 401 with the header that starts a new login. It may do exactly what a token for Claude may do, not more.
10. Without `SAMMICH_PUBLIC_URL`, all OAuth paths answer 404, the 401 is as before, and fixed tokens work.
11. No code, secret, token, name of an app or query of these requests is in the logs, also with errors and with `DEBUG`. The stored values are hashes.
12. The memory of the app under the load test grows by at most 10 MB. The migration works on a database with data of the version before.
13. `Accept` missing, `*/*`, `application/json`, both types with q-values, and `text/html`: the first four work, the last is refused.
14. `deploy/tests/compare-compose.sh` and `shellcheck` pass.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/021-any-ai-app -b task/021-any-ai-app main
```

Docker must run. For the TypeScript SDK and the Inspector you need Node 22 or newer. Install both outside of the repository. A throwaway stack: `docker compose -p sammich-oauth up --build -d --wait` in your worktree, with your own `.env`, random passwords and another `SAMMICH_HTTP_PORT`. OAuth needs an HTTPS address: put a small proxy with a certificate of its own in front, as `dashboard/e2e/proxy.ts` does. Never touch another stack.

Before finishing, run `./mvnw verify` in `backend/`, `scripts/load-test.py` against your stack, and `deploy/tests/compare-compose.sh`.

Commit all your work on your branch, including the report. Do not merge or push. Never print passwords, codes or tokens. Remove every container, volume and image you created. Keep the worktree.

## 7. Report

Write `docs/reports/021-any-ai-app.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each
2. **Which app connects how:** a table with the app, the way, the official source with its date, and whether you tested it
3. **Threats:** each attack of criterion 5 and others you thought of, with the protection and the test
4. **Changed schemas and existing tests:** each with its reason
5. **Test output:** the final lines of all checks
6. **Acceptance criteria:** each number with pass or fail and how you checked it
7. **For the page `/connect`:** what the next worker needs to know about the API, with examples of the answers
8. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `021 done` or `021 blocked: <reason>`.
