# Sammich

Open-source, self-hosted nutrition tracker for one household. Several people are being added from task 030 on; until then there is one. Any AI app that speaks MCP, such as Claude, logs meals through a remote MCP server, iOS Shortcuts and Android HTTP Shortcuts use REST, and a widget and a PWA show the day.

If you were given a task from `docs/tasks/`, you are a worker. Do exactly that task, commit it on its branch and write the report it asks for.

If you were asked to lead the project, you are the overseer. Read `docs/OVERSEER.md` and `docs/HANDOVER.md` instead of the rules for workers below.

## Read first

Your task file names the files and sections to read. Read only those, and search further only if something is missing.

- Read a long document by section: `grep -n '^#' docs/ARCHITECTURE.md`, then only the lines you need. **Its contracts are binding.**
- Do not read `docs/OVERSEER.md`, `docs/HANDOVER.md`, `docs/STATUS.md` or old reports, unless your task names them.
- `docs/DECISIONS.md` says why something was decided, `docs/INDEX.md` lists all documents. Search in them instead of reading them.

Never ask the user questions. The user only passes tasks on.

- If something is unclear, choose the safest option within your scope and record it under "Deviations" in your report.
- If a task contradicts these files, or a contract cannot work, do not change the contract. Finish what is not affected, then document the blocker in your report.

## Stack

Java 25, Spring Boot 4.2, Spring AI 2.1, Maven (wrapper), PostgreSQL 18, Flyway, Testcontainers. Dashboard: Next.js 16 static export, TypeScript, Node 24.

Spring Boot 4 and Spring AI 2 renamed many artifacts and packages. Check the official docs for the version in `pom.xml` instead of relying on memory.

## Layout

| Path | Content |
|---|---|
| `backend/` | Spring Boot application, package `sammich` |
| `dashboard/` | Next.js PWA: `src/` and end-to-end tests in `e2e/` |
| `Dockerfile` | image with the backend and the dashboard |
| `clients/ios-widget/` | widget for the iPhone: one script for Scriptable, and its tests. Run them there with `node --test`. |
| `clients/ios-shortcuts/`, `clients/android-http-shortcuts/` | quick logging, see `docs/guides/quick-logging.md`, with tests that run the same way |
| `deploy/` | installation for permanent use, complete without the rest of the repository |
| `scripts/` | create a token, load test, send the image to a server |
| `docs/` | architecture, decisions, status, `guides/`, `tasks/` (prompts), `reports/` (worker reports) |
| `compose.yaml` | stack for development |

## Commands

Run from `backend/`. Docker must be running, because tests use Testcontainers.

| Command | Purpose |
|---|---|
| `./mvnw verify` | build and run all tests |
| `./mvnw test -Dtest=ClassName` | run one test class |
| `./mvnw spring-boot:test-run` | run locally with a throwaway database |

Run from `dashboard/`, with Node 24:

| Command | Purpose |
|---|---|
| `npm ci` | install dependencies |
| `npm run lint`, `npm run typecheck`, `npm test` | static checks and unit tests |
| `npm run build` | static export to `out/` |
| `npm run e2e` | end-to-end tests with their own Compose stack. Needs `npx playwright install chromium webkit` once. |

From the repository root: `docker compose up --build -d` starts the stack. It needs a `.env` file, see `.env.example`. After a change to a Compose file or to `scripts/create-token.sh`, run `deploy/tests/compare-compose.sh`.

**Keep the output short.** Send long output to a file, and show only the failures and the result, at most the last 100 lines. For the backend:

```bash
mkdir -p target && ./mvnw -B -ntp verify > target/verify.log 2>&1; echo "exit $?"
grep -E '^\[ERROR\]|Tests run:[^T]*$|BUILD' target/verify.log | tail -100
```

For the dashboard, add `-- --reporter=dot` to `npm test` and `npm run e2e`.

- Run only the affected tests while you work, and the full suite once at the end.
- Never print whole logs, lockfiles, generated files or large diffs. Start with `git diff --stat`.

## Rules

**Domain**
- `BigDecimal` for every nutrition value and amount. Never `double` or `float`, also not in tests or JSON mapping.
- All nutrition math lives in the service layer. REST controllers and MCP tools only map input and output.
- The backend never calls an LLM.
- Entries keep their snapshot. A product edit must never change an existing entry.
- "Today" always means the configured timezone. Inject `java.time.Clock`; never call `now()` without it.

**Database**
- Every schema change is a new Flyway migration. Never edit a merged migration.
- Hibernate only validates the schema (`ddl-auto=validate`).
- Tests run against real PostgreSQL through Testcontainers, never H2.

**Security**
- No secrets, tokens or real meal data in code, tests, logs, commits or reports. Test data is invented.
- Nothing about a real installation, such as its device, domain or address, in tracked files. It belongs in `local/`, which Git ignores.
- Never use the MCP connector "Sammich" or a real server for tests. It has real data. Start a throwaway stack.
- No default credentials. A missing or blank secret stops the application at startup.
- Never log request bodies, product names, meal values, tokens or `Authorization` headers.
- Never publish the PostgreSQL port or the management port.
- Every new endpoint requires authentication unless the architecture document lists it as an exception.

**Working style**
- Change only the files your task allows.
- Do not add dependencies the task does not name. If one seems necessary, find a way without it or document the blocker.
- Keep code simple. Do not build for features that are not in the task.
- One branch per task, named in the task. Commit all your work there. Do not merge, push or rewrite history.
- Finish every task with `docs/reports/NNN-name.md` on the same branch: result, acceptance criteria, test numbers, deviations, open problems. **At most 30 lines,** and no code that the diff already shows.
- After two failed attempts at the same problem, stop. Commit what works and report what you tried.
- Never weaken, skip or delete a test to make it pass.
- Commit messages: imperative, for example `Add product search`.
- Code, comments and docs are in English.
