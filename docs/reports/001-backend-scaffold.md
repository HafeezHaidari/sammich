# Report 001: Backend scaffold and Docker Compose

Result: done. All ten acceptance criteria pass.

## Changes

| File | Content |
|---|---|
| `backend/pom.xml` | Spring Boot 4.2.1, Java 25, exactly the dependencies start.spring.io generates |
| `backend/mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`, `.gitattributes` | Maven wrapper from start.spring.io |
| `backend/src/main/java/sammich/SammichApplication.java` | entry point |
| `backend/src/main/java/sammich/DatabasePasswordCheck.java` | stops startup when the password is missing or blank, before the first connection |
| `backend/src/main/java/sammich/MissingDatabasePasswordException.java` | names the variable, contains no value |
| `backend/src/main/java/sammich/MissingDatabasePasswordFailureAnalyzer.java` | short startup error instead of a stack trace |
| `backend/src/main/resources/META-INF/spring.factories` | registers the failure analyzer |
| `backend/src/main/resources/application.yaml` | database, JPA, Flyway, ports, health and graceful shutdown |
| `backend/src/test/java/sammich/TestcontainersConfiguration.java` | throwaway PostgreSQL 18 |
| `backend/src/test/java/sammich/TestSammichApplication.java` | entry point for `spring-boot:test-run` |
| `backend/src/test/java/sammich/SammichApplicationTests.java` | PostgreSQL version, health and exposed endpoints |
| `backend/src/test/java/sammich/DatabasePasswordCheckTests.java` | startup failure for missing, empty and whitespace-only passwords |
| `backend/Dockerfile`, `backend/.dockerignore` | multi-stage image |
| `compose.yaml` | `app` and `db` |
| `.env.example` | the three variables of task 001 |
| `README.md` | 29 lines |

## Test output

`./mvnw verify`, with no `SAMMICH_*` variable set:

```text
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.DatabasePasswordCheckTests
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in sammich.SammichApplicationTests
[INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  22.962 s
```

`docker compose ps`:

```text
NAME            IMAGE         COMMAND                  SERVICE   CREATED         STATUS                   PORTS
sammich-app-1   sammich-app   "java -XX:MaxRAMPerc…"   app       8 seconds ago   Up 5 seconds (healthy)   127.0.0.1:8080->8080/tcp
sammich-db-1    postgres:18   "docker-entrypoint.s…"   db        8 seconds ago   Up 7 seconds (healthy)   5432/tcp
```

`docker compose exec app id`:

```text
id: cannot find name for user ID 10001
id: cannot find name for group ID 10001
uid=10001(10001) gid=10001(10001) groups=10001(10001)
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify`, output above |
| 2 | pass | `healthIsUpOnManagementPortWithoutDetails` and `runsAgainstPostgres18` |
| 3 | pass | `healthIsNotAvailableOnAppPort` expects 404. Same result with `curl` against the Compose stack. |
| 4 | pass | `DatabasePasswordCheckTests` checks exception and printed message. Also confirmed by running the image without a password and with a blank one. |
| 5 | pass | `docker compose config -q` exits 1 when the variable is missing, empty in the env file, and empty in the shell |
| 6 | pass | `docker compose up --build -d --wait` with a generated password, both `healthy` |
| 7 | pass | `docker compose ps` above. `5432/tcp` is the image's exposed port without a host mapping. Ports 5432 and 8081 refuse connections on the host. |
| 8 | pass | table with one row created, `down`, `up -d`, row still there, table dropped |
| 9 | pass | uid 10001, output above |
| 10 | pass | `git status` lists neither `.env` nor `backend/target/` |

Also checked:

- `./mvnw spring-boot:test-run` starts without `.env`, reports `UP` on 8081 and shuts down gracefully on SIGTERM.
- With `db` stopped, the app's health check command does not succeed. It hangs, so Docker's 5 s timeout counts it as failed.
- The database password does not appear in the app's log.
- With a 512 MB container limit, the maximum heap is 308 MB.

## Deviations

- **Database location uses Spring's own variable.** `compose.yaml` sets `SPRING_DATASOURCE_URL`. A new `SAMMICH_` variable for host, name or user would have extended the configuration contract.
- **Numeric user without a name.** `USER 10001:10001` needs no `RUN` in the runtime stage, so multi-arch builds need no emulation at all. `id` therefore prints "cannot find name" and exits with 1.
- **The image build skips tests**, because they need Docker. They run in `./mvnw verify`.
- **Tests set `SAMMICH_DB_PASSWORD`** to the throwaway container's own password through a `DynamicPropertyRegistrar`, so the startup check needs no exception for tests.
- **The actuator index page is off**, so `health` is the only thing on the management port. Its body also lists the group names `liveness` and `readiness`.
- **`postgres:18` and `eclipse-temurin:25-*` are not pinned** to a minor version or digest, as the task names these tags.

## Open problems

- **No container memory limit.** The heap is limited to 60% of container memory, but `compose.yaml` sets no limit, so on a large host that is 60% of Docker's memory. Decide after the measurement in milestone 3.
- **Flyway warns "No migrations found"** at startup until task 002 adds one.
- **Changing `SAMMICH_DB_PASSWORD` later** does not change it in an existing database, which is how the PostgreSQL image works. `.env.example` says so.
- **Not tested:** a multi-arch build (task 003). Only arm64 was built.
- **Cleanup:** the stack, its volume `sammich_db-data` and the generated `.env` were removed. The image `sammich-app` remains in the local Docker cache.
