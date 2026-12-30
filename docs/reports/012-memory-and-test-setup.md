# Report 012: Memory limit and setup for the test with Claude

The app now stays below 400 MiB in every run with the limit of 512 MB. Before, the same load killed it. The setup for the test with Claude works locally. **The real tunnel was never started**, as the task demands.

## Changes

| File | Change |
|---|---|
| `backend/Dockerfile` | limits for heap, metaspace, code cache, direct buffers, stacks and malloc arenas; serial collector; only the first compiler |
| `backend/src/main/resources/application.yaml` | virtual threads, 5 database connections, 400 connections, queue of 100, timeout of 20 s |
| `compose.yaml` | 512 MB for `app` (`SAMMICH_APP_MEMORY`), 256 MB for `db`, both without swap; smaller settings for PostgreSQL |
| `.env.example`, `README.md` | `SAMMICH_APP_MEMORY`, section "Memory" |
| `compose.claude-test.yaml` | port 18080, access log, tunnel behind a profile |
| `scripts/claude-test.sh` | `start`, `start --local`, `status`, `stop` |
| `scripts/load-test.py` | phases `load`, `flood`, `logins`, `slow` |
| `targets/SuggestionRules.java`, `TargetWarning.java` | warning `UNDERWEIGHT` |
| `SuggestionRulesTests`, `SuggestTargetsTests` | tests for `UNDERWEIGHT` |
| `auth/SlowClientTests.java` | new: 250 unfinished requests do not block another one |

## Cause and fix

**Cause: glibc's malloc keeps freed memory.** glibc opens up to 8 arenas per CPU core. The old app had 64 arenas with 322 MiB, and 268 MiB of that was free but never returned to the system. The JVM does not count it, so a smaller heap could not help.

Two smaller causes came on top: G1 needs about 50 MB for itself, and the size of the heap followed the memory of the Docker VM when there was no limit.

Memory in MB, 8 cores, from native memory tracking (which itself needs 6 to 7 MB). "Before" has no limit, because the app does not survive the load with 512 MB. "Under load" is after one run before the change, and after three runs with the change.

| Area | Before, rest | Before, load | After, rest | After, load |
|---|---|---|---|---|
| Heap | 108 | 176 | 73 | 206 (its maximum) |
| Class metadata (class and metaspace) | 86 | 93 | 82 | 86 |
| Code cache | 25 | 37 | 14 | 22 |
| Garbage collector | 51 | 53 | 0 | 1 |
| Thread stacks (number of threads) | 5 (60) | 7 (70) | 3 (34) | 3 (32) |
| Symbols, shared classes, internal, others | 39 | 42 | 38 | 40 |
| **Sum known to the JVM** | **315** | **409** | **211** | **359** |
| Resident memory of the process | 487 | 612 | 234 | 397 |
| **Not known to the JVM** (malloc, mapped files) | **172** | **203** | **23** | **38** |
| malloc arenas | not read | 64 with 322 MiB | 2 with 50 MiB | 2 with 58 MiB |

- The values of malloc overlap with areas that the JVM knows, for example symbols, so they cannot be added.
- `System.trim_native_heap` made the old process 84 MB smaller at once, which confirms the cause.
- The old image with 512 MB: killed with exit code 137 in the first run, 17 calls failed, the container restarted.

| Setting | Reason |
|---|---|
| `MALLOC_ARENA_MAX=2` | the main fix |
| `-XX:+UseSerialGC` | no memory and no threads per core |
| `-XX:MaxRAMPercentage=40` | 205 MB of 512 MB. The rest is needed outside of the heap. |
| `-XX:TieredStopAtLevel=1` | the second compiler needs much memory for a short time, and one user needs no peak speed |
| `-XX:MaxMetaspaceSize=128m`, `-XX:ReservedCodeCacheSize=48m`, `-XX:MaxDirectMemorySize=16m`, `-Xss1m` | upper bounds above the measured use |
| Virtual threads, at most 16 carriers | see below |
| `max-connections: 400`, `accept-count: 100`, `connection-timeout: 20s` | limit of simultaneous requests. Others wait or are refused by the system. |
| 5 database connections instead of 10 | limits simultaneous work and the memory of the database |
| `shared_buffers=64MB`, `maintenance_work_mem=16MB`, `max_connections=20`, no parallel queries | keep the database below 256 MB |

**Why virtual threads:** a slow body blocks the thread of its request. With platform threads, 200 slow clients made every valid call fail for 30 seconds. With virtual threads the longest one took 77 ms. `SlowClientTests` fails without the setting.

**Upper bound:** heap 205 + class metadata 128 + code 48 + direct buffers 16 + shared classes, symbols and others about 35 + malloc about 58 + stacks 3 = about 493 MB. The last three are measured and have no hard limit.

## Measurements

arm64, 8 cores, Docker Desktop. All values in MiB. Every run had `RestartCount` 0, `OOMKilled` false and no OOM event.

**Criterion 3: three load runs in a row on one container, 1200 calls each**

| CPU | Succeeded | Seconds | Longest call |
|---|---|---|---|
| no limit | 3 × 1200 of 1200 | 2.4, 2.5, 3.1 | 196 ms |
| 1 | 3 × 1200 of 1200 | 15.9, 14.4, 15.7 | 1528 ms |

**Criterion 4: attacks on a fresh container**

| Attack | Answers | Longest valid call, no CPU limit | Longest valid call, 1 CPU |
|---|---|---|---|
| 20,000 requests without credential | 20,000 × 401 | 215 ms | 2615 ms |
| 2,000 wrong logins with 64 KB | 10 × 401, 1990 × 429 | 226 ms | 308 ms |
| 200 slow bodies for 30 s | all 200 still open | 187 ms | 77 ms |

All valid calls succeeded. With 1 CPU the order was as in the task. Without a CPU limit, the slow bodies came first, because a blocked address is refused before its body is read.

**Criterion 6:** healthy 6 seconds after `docker compose up`, with 1 CPU and 512 MB. A slower processor needs longer.

**Criteria 7 and 8: memory of the containers** (cgroup, with file cache)

| Moment | app | db |
|---|---|---|
| after start | 215 | 83 |
| after three load runs, no CPU limit | 334 | 146 |
| 1 minute later | 334 | 150 |
| after three load runs, 1 CPU | 370 | 113 |
| 1 minute later | 370 | 113 |
| after the attacks, 1 CPU | 297 | 67 |
| highest value in all runs | 382 | 207 |

- The JVM does not give heap back, so the app does not shrink after load.
- Most of the database's memory is file cache, which the system can take back. Processes and shared memory were at most 78.
- The log of the database had no error in the final runs. In earlier runs, `load-test.py` tried to create products that already existed, which the app handles. It now looks products up first.

**Harder than required, 1 CPU and 512 MB:** 350 connections with nearly complete bodies of 64 KB each, then 300 clients with 1200 `log_meal` of 30 items. Everything succeeded, valid calls took at most 90 ms, and the app stayed at 375 MiB.

**Smallest limit:** 320 MB passed criteria 3 and 4 with 1 CPU, with a peak of 303 MiB. 256 MB was killed. Values in between were not tested. 512 MB stays the default, as a reserve for new features.

## For the hosting decision

| Part | MB | Source |
|---|---|---|
| app | 512 | limit, highest measured 382 |
| db | 256 | limit, highest measured 207 |
| Linux and Docker | 150 to 250 | assumption |
| tunnel or proxy | 30 to 60 | assumption, the tunnel was not started |

- **1 GB should be enough, with little reserve.** The measured peaks add up to about 590 MB, plus 180 to 310 MB for the rest. If both containers reach their limits, it can be up to 1080 MB, so 1 GB then needs swap for the system.
- **2 GB is comfortable**, for example for backups and updates.
- **The image should not be built on a server with 1 GB.** Maven needs more. Use the published image.
- Nothing was measured on such a server, and nothing on amd64.

## Setup for the test

For the real test, run `scripts/claude-test.sh start` without `--local` and type `yes`.

`scripts/claude-test.sh start --local`, on a fresh clone:

```text
Created .env.claude-test with random passwords.
Building and starting the stack. The first time takes a few minutes ...
Token: copied to the clipboard. It is not shown, and a new start creates another one.
Local address: http://127.0.0.1:18080/mcp
Remove everything after the test: scripts/claude-test.sh stop
```

`scripts/claude-test.sh status`:

```text
app: healthy
db: healthy
tunnel: not running
token last used: 2026-12-30 10:11 UTC, up to 5 minutes later
products: 0
entries: 1
targets: 0
last requests:
access method=POST path=/api/v1/auth/login status=200 duration=31ms origin="-" accept="*/*" content-type="application/json" mcp-protocol-version="-" user-agent="curl/8.7.1"
access method=POST path=/api/v1/tokens status=201 duration=13ms origin="-" accept="*/*" content-type="application/json" mcp-protocol-version="-" user-agent="curl/8.7.1"
access method=POST path=/api/v1/auth/logout status=204 duration=4ms origin="-" accept="*/*" content-type="-" mcp-protocol-version="-" user-agent="curl/8.7.1"
access method=POST path=/mcp status=200 duration=68ms origin="https://claude.ai" accept="application/json, text/event-stream" content-type="application/json" mcp-protocol-version="2025-06-18" user-agent="curl/8.7.1"
access method=POST path=/mcp status=200 duration=11ms origin="-" accept="application/json, text/event-stream" content-type="application/json" mcp-protocol-version="-" user-agent="curl/8.7.1"
access method=POST path=/mcp status=401 duration=6ms origin="-" accept="*/*" content-type="-" mcp-protocol-version="-" user-agent="ev\"il\tagent"
```

`scripts/claude-test.sh stop`:

```text
The tunnel and the stack are stopped.
Delete all data of the test and .env.claude-test? Type "yes" to continue: Deleted.
```

## Test output

```text
[INFO] Tests run: 1056, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  43.520 s
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | `./mvnw verify` |
| 2 | pass | table above |
| 3 | pass | `scripts/load-test.py` three times on one container |
| 4 | pass | `scripts/load-test.py flood logins slow` |
| 5 | pass | the same with `cpus: 1` |
| 6 | pass | time until `docker compose up --wait` returned |
| 7 | pass | `memory.current` and `memory.peak` of both containers |
| 8 | pass | cgroup values, and no `ERROR` in the log of the database in the final runs |
| 9 | pass | fresh clone, with the normal stack running. Its containers and volumes were the same before and after. After `stop`, no container, volume, network, image or file of the test stack was left. |
| 10 | pass | searched for the token and both passwords in the output, in both logs, and in 58,695 lines of process arguments recorded during a `start`: no match. Query, cookie, other headers and meal names were not in the logs either. |
| 11 | pass | `config` is valid. The image printed `cloudflared version 2026.12.2`. |
| 12 | pass | `SuggestionRulesTests.warnsAboutKeepingUnderweight`, `SuggestTargetsTests.warnsAboutKeepingUnderweight` |
| 13 | pass, `stack` job only locally | `shellcheck` and `actionlint` report nothing. The commands of the `stack` job were run by hand, because nothing was pushed. |

**The part with the tunnel was tested with a stand-in**: a container that prints the expected log lines, and a `curl` that answers 401 for the public address. This covered `no` and `yes`, a second `start`, a tunnel that stops, an interrupted `start`, and `stop`. The real tunnel container was created but not started, to check that `stop` removes it.

## Deviations

1. **Virtual threads** change how all requests run. The task does not name them, but limiting platform threads fails criterion 4.
2. **The tunnel has a profile**, so that `docker compose up` with both files cannot open it by accident.
3. **Every `start` creates a new token.** Older ones stay valid until `stop` deletes the data.
4. **`start` asks before it does anything**, not only right before the tunnel. If the tunnel is already open, it does not ask again.
5. **If `start` fails or is interrupted after the tunnel was opened, the script closes it.**
6. **`stop` also removes the image that Compose built for the test.** The downloaded image of the tunnel stays.
7. **`load-test.py` spreads its meals over 30 days.** All on one day would give answers of several MB, which no user has.
8. **The access log has no time**, because the task lists all allowed fields. `docker logs -t` adds it.

## Open problems

- **The real tunnel is untested:** the log lines the script looks for, the public address, and the memory of `cloudflared`. If the address cannot be found, `start` stops after 2 minutes and closes the tunnel.
- **More than 400 slow connections still lock others out**, until they close. The app survives, but only a proxy with a limit per address can prevent this. Relevant for milestone 4.
- **Through the tunnel, all strangers share one address** for failed logins. They can block logins for each other, but not a valid token, and not the login of the script, which comes from another address.
- **A client with a valid token can still fill the heap**, for example with very large days. Such calls then fail with an error. This was not tested.
- **`SAMMICH_APP_MEMORY` below 320 MB** is accepted, although the app is then killed under load.
- **The access log shows the path as the client sent it.** Whoever puts a secret in the path will find it there.
- `docs/STATUS.md` still has the old values. The task does not allow changing it.
