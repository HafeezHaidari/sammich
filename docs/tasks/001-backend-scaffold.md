# Task 001: Backend scaffold and Docker Compose

You are a worker on Sammich, a self-hosted nutrition tracker. The repository contains only documentation so far.

## 1. Goal and context

Create a Spring Boot application that starts, connects to PostgreSQL, runs Flyway and reports its health, both in tests and through Docker Compose. Later tasks add the schema, CI and features.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`, sections "Components" and "Configuration"
3. `docs/DECISIONS.md`, section "Stack"

## 2. Scope

You may create or change only:

- `backend/**`
- `compose.yaml`
- `.env.example`
- `README.md`
- `.dockerignore` files where needed
- `docs/reports/001-backend-scaffold.md`

Build the following.

**Maven project in `backend/`**
- Single module with Maven wrapper, group and artifact `sammich`, base package `sammich`, Java 25, Spring Boot 4.2.1.
- Dependencies, matching what start.spring.io generates for Boot 4.2.1: `spring-boot-starter-webmvc`, `-data-jpa`, `-validation`, `-actuator`, `-flyway`, `flyway-database-postgresql`, `postgresql`, the matching test starters, `spring-boot-testcontainers`, `testcontainers-junit-jupiter`, `testcontainers-postgresql`.
- No version overrides for anything Spring Boot manages.

**Application configuration**
- Database password from `SAMMICH_DB_PASSWORD`, with no fallback value anywhere. Database host, name and user may have defaults.
- If the password is missing or blank, the application stops at startup with a message that names the variable. The message never contains a value.
- `ddl-auto=validate` and `open-in-view=false`.
- Flyway enabled. There are no migrations yet, and that must not stop the application.
- Management port 8081, separate from the app port 8080. Expose only `health`, without details.
- Graceful shutdown.

**Local development**
- `./mvnw spring-boot:test-run` starts the app with a throwaway PostgreSQL 18 container and needs no `.env` file.

**`backend/Dockerfile`**
- Multi-stage. The build stage uses `--platform=$BUILDPLATFORM`, so multi-arch builds need no emulation for Maven.
- Runtime on `eclipse-temurin:25-jre`, as a non-root user, with the heap limited relative to container memory.
- Dependencies are cached separately from source code.

**`compose.yaml`**
- Services `app` and `db`, with `db` on `postgres:18`.
- From version 18 on, the PostgreSQL image expects the volume at `/var/lib/postgresql`, not `/var/lib/postgresql/data`.
- `db` publishes no port. `app` publishes only 8080, on `${SAMMICH_HTTP_BIND:-127.0.0.1}:${SAMMICH_HTTP_PORT:-8080}`. Port 8081 is never published.
- Compose refuses to start when `SAMMICH_DB_PASSWORD` is missing or empty.
- Health checks for both services. `app` waits for a healthy `db`. `eclipse-temurin:25-jre` contains neither `curl` nor `wget`; do not install packages just for the health check.
- `restart: unless-stopped` for both.

**`.env.example`**
- All three variables for task 001, with a comment on how to generate a password. `SAMMICH_DB_PASSWORD` is empty.

**`README.md`**
- At most 40 lines: what Sammich is, that it is in early development and must not be exposed to the internet yet, how to start it, and the licence (AGPL-3.0). No feature promises.

## 3. Contracts

- Variable names and defaults: "Configuration" in `docs/ARCHITECTURE.md`
- Rules on secrets, logging and ports: `CLAUDE.md`

## 4. Non-goals

- No tables, entities, migrations, controllers or services
- No Spring Security, Spring AI or MCP
- No CI workflow, image publishing or dashboard
- No `SAMMICH_TIMEZONE` or other later variables
- No Lombok, MapStruct or other extra libraries
- No changes to `CLAUDE.md`, `LICENSE`, `.gitignore` or anything in `docs/` except your report. If one needs a change, note it in the report.

## 5. Acceptance criteria

1. `./mvnw verify` passes in `backend/` with Docker running and no environment variables set.
2. A test starts the full application against PostgreSQL 18 in Testcontainers and gets `UP` from the health endpoint on the management port.
3. A test shows that health is not available on the app port.
4. Tests show that startup fails for a missing password and for a blank one, and that the message names `SAMMICH_DB_PASSWORD`.
5. `docker compose config` fails without `SAMMICH_DB_PASSWORD` and when it is empty.
6. With a generated password in `.env`, `docker compose up --build -d` brings both services to `healthy`.
7. `docker compose ps` shows only `127.0.0.1:8080` as a published port.
8. Data survives `docker compose down` followed by `docker compose up -d`. Prove it with a temporary table that you remove afterwards.
9. The app container does not run as root.
10. `git status` shows no `.env` file and no build output.

## 6. Branch and commands

Work in the main checkout on branch `task/001-backend-scaffold`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

```bash
docker compose ps
```

```bash
docker compose exec app id
```

Generate the password for your local `.env` yourself. Clean up with `docker compose down`. Use `docker compose down -v` only on the volume you created for this task. Never print the password from `.env`.

## 7. Report

Write `docs/reports/001-backend-scaffold.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files created, with one line each
2. **Test output:** the final lines of `./mvnw verify`, and the output of `docker compose ps` and `id`
3. **Acceptance criteria:** each number with pass or fail and how you checked it
4. **Deviations:** anything you did differently, and why
5. **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `001 done` or `001 blocked: <reason>`.
