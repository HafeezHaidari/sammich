# Task 030: Every diary belongs to a person

**Recommended:** Opus, effort medium, in a fresh session. A mistake here shows one person the meals of another, and the migration changes real data.

## 1. Goal

Sammich gets several people per installation. This task does the part that nobody sees: every meal, target and token belongs to a person, and everybody reaches only their own. After it, there is still exactly one person, **the owner**, and everything works as before. Creating people and logging in with a name follow in the next task.

## 2. Read

| What | Why |
|---|---|
| `docs/ARCHITECTURE.md`, "People" and the tables in "Data model" | **the contract, binding** |
| `backend/src/main/resources/db/migration/V1__create_schema.sql`, `V2__add_oauth.sql` | what `V4` changes |
| `auth/`: `Credential`, `AccessTokenService`, `RequestCredentials`, `AuthController`, `TokenController`, `ConnectionController`, `OAuthConnections` | where a token is created and found |
| `meal/`: `MealService`, `MealLogQueries`, `EntryService`, `EntryQueries`, `DayService`, `DayQueries`, their controllers and tools | every query needs the person |
| `targets/`: `TargetService`, `TargetController`, `GetTargetsTool`, `SetTargetsTool` | the same |
| `product/`: `ProductService`, `CandidateQueries`, `SearchProductsTool`, `ProductController` | products are shared, but `lastLoggedAt` and `lastAmount` are personal |
| Tests: `MigrationTests`, `RestTests`, `mcp/McpTests`, `auth/TestTokens`, `meal/RangeQueryCountTests` | patterns, and how tests create tokens |

Paths without a folder are below `backend/src/main/java/sammich/` or `backend/src/test/java/sammich/`.

## 3. Scope

Change only `backend/**` and the report. Another worker changes `dashboard/` at the same time.

1. **Migration `V4`** as in the contract. Existing rows belong to the owner, whom the migration creates.
2. **`Credential`** has the ID of its person. Controllers and tools pass it on explicitly to the services. No global state, no `ThreadLocal`.
3. **Every query for meals, entries, targets, tokens, and the last use of a product** filters by the person. Services have no variant without a person, so that nobody can forget it.
4. **Login, tokens and OAuth:** the owner password creates a session of the owner. A new token belongs to the person who creates it. An app that is allowed on `/connect` gets a token of the person who decided.

**Not part of it:** creating, renaming or removing people, a name at the login, passwords of other people, any change of a request or answer of REST or MCP, texts of tools, `dashboard/`, `deploy/`, documents.

## 4. Rules that matter here

- Merged migrations are never edited. Tests run against real PostgreSQL.
- Whoever asks for the entry or token of another person gets `NOT_FOUND`, the same as for one that does not exist.
- Whoever needs several rows of `oauth_app`, `oauth_request` and `oauth_code` locks the app first.
- No names, meals or tokens in logs. `BigDecimal` for every value.

## 5. Acceptance criteria

1. **Isolation:** one test class creates a second person directly in the database, with tokens of every kind, and runs **every** REST endpoint and MCP tool as both. Nobody sees, changes, counts or removes anything of the other: days, ranges, summary, entries, targets with history, tokens, last use of a product, the check for possible duplicates.
2. That class fails if an endpoint or tool is added that it does not cover. It takes the lists from the application, not from a copy.
3. The same idempotency key of two people stores two meals. The same key of one person works as before, also at the same time.
4. The database itself refuses an entry whose person is not the one of its meal, and a meal whose person is not the one of its token.
5. **Migration:** a database of version 3 with tokens (also revoked ones and sessions), meals, estimates, targets and used OAuth codes has all rows unchanged afterwards, and all belong to the owner. An old token still works. 100,000 entries take less than 10 seconds.
6. Going back is only possible with a backup, as before. No `V5`.
7. The list of days still needs the same number of queries. `EXPLAIN` shows an index with the person for a day and for the last use of a product. The report has both in one line each.
8. No answer of REST or MCP changes. All existing tests pass. They change only where they write to the database or call a service directly.
9. `./mvnw verify` passes.

## 6. Commands

```bash
git worktree add .claude/worktrees/030-data-per-person -b task/030-data-per-person main
```

Docker must run. While you work, run only affected test classes, with the quiet commands from `CLAUDE.md`. At the end once `./mvnw verify`. Never use a real installation or the connector "Sammich".

## 7. Report

`docs/reports/030-data-per-person.md`, at most 30 lines: result, each criterion with pass or fail, test numbers, deviations, open problems.

After two failed attempts at the same problem, stop, commit what works and report it. End your reply with one line: `030 done` or `030 blocked: <reason>`.
