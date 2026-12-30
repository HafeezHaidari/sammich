# Task 012: Memory limit and setup for the test with Claude

You are a worker on Sammich, a self-hosted nutrition tracker. All features of milestone 3 exist. Two things are missing before the test with the real Claude app: the app must run reliably with little memory, and the test must be easy to start.

## 1. Goal and context

**The problem.** With a memory limit, the app is killed under load (exit code 137, `OOMKilled` true). Measured on arm64 with 20 clients in parallel that send 1200 tool calls, a third of them `log_meal` with 30 items:

| Limit | Maximum heap | Result |
|---|---|---|
| none | 60% | peak 1.0 GiB, no failure |
| 768 MB | 60% | killed |
| 512 MB | 60% | killed |
| 512 MB | 40% | killed |

A smaller heap alone does not help, so much of the memory is outside of the heap. One user never causes this load, but the size of the server and its cost depend on the limit, and a flood of requests from strangers must not stop the app.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Protection against abuse", "Suggested targets", "Configuration"
3. `docs/DECISIONS.md`: "Memory" and "Targets"
4. `backend/Dockerfile`, `compose.yaml`, `backend/src/main/resources/application.yaml`, `scripts/create-token.sh`

## 2. Scope

You may create or change only:

- `backend/Dockerfile`, `backend/src/main/resources/application.yaml`, `compose.yaml`, `.env.example`
- `compose.claude-test.yaml`, `scripts/claude-test.sh`, `scripts/load-test.py`
- `backend/src/main/java/sammich/targets/**` and tests, only for part C
- `backend/src/test/**` for tests of new settings
- `README.md`, one short section about memory
- `docs/reports/012-memory-and-test-setup.md`

**A. Memory**
- Find the cause first, for example with native memory tracking, and name it in the report with numbers. Likely places are thread stacks, native allocations per thread, metaspace, code cache, buffers and the number of worker threads. Do not only try values.
- Limit what can grow: threads, queued connections and memory areas, so that the total has a known upper bound. One user needs little parallelism. Excess requests wait or are refused; they never stop the app.
- `compose.yaml` sets limits: 512 MB for `app` and 256 MB for `db`, each without extra swap. `SAMMICH_APP_MEMORY` changes the one for the app. If 512 MB cannot be reached reliably, use the smallest multiple of 64 MB that can, and explain why.
- `scripts/load-test.py` reproduces the load with Python's standard library only. It reads the token from the environment, creates invented data, and is meant for a throwaway stack. It says so and refuses any address other than localhost.

**B. Setup for the test with Claude**
- `scripts/claude-test.sh start`: creates `.env.claude-test` with random passwords and mode 600 if it does not exist, starts a separate stack with its own project name `sammich-claude-test`, its own volume and `127.0.0.1:18080`, starts a Cloudflare Quick Tunnel, waits until the public address answers 401 at `/mcp`, creates a `CLAUDE` token, and prints the address for the connector. On macOS the token goes to the clipboard and is not printed. Otherwise it is printed.
- Before it starts the tunnel, the script says that the app will be reachable from the internet, and continues only after the user types `yes`. `--local` starts everything except the tunnel, for your own tests.
- `scripts/claude-test.sh status`: whether both services are healthy, when the token was last used, how many products, entries and targets exist, and the last 20 lines of the access log. No names, values or tokens.
- `scripts/claude-test.sh stop`: stops the tunnel and the stack, and after a confirmation deletes the volume and `.env.claude-test`. It touches nothing outside of this project.
- `compose.claude-test.yaml` contains the tunnel (`cloudflare/cloudflared:2026.12.2`, `tunnel --no-autoupdate --url http://app:8080`) and an access log on standard output with method, path without query, status, duration, and the headers `Origin`, `Accept`, `Content-Type`, `MCP-Protocol-Version` and `User-Agent`. Nothing else, and only in this setup.

**C. Warning for underweight**
- `suggest_targets` with `MAINTAIN` and a BMI below 18.5 returns the warning `UNDERWEIGHT`, as described in the architecture document.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above
- `CLAUDE.md`, all rules. Secrets never appear in arguments, output or logs.

## 4. Non-goals

- **Never start the tunnel yourself.** Making the app reachable from the internet is the user's decision. Test with `--local`.
- No native image, no other framework or server, no removal of features
- No proxy, HTTPS or deployment setup
- No new Maven dependencies. No existing test changes, except the assertion lists that part C extends.

## 5. Acceptance criteria

1. `./mvnw verify` passes.
2. The report explains the cause with a table of memory areas before and after, at rest and under load.
3. With the final limits, `scripts/load-test.py` runs three times in a row on the same container: 20 clients, 1200 calls each time. Every call succeeds, `RestartCount` is 0, `OOMKilled` is false.
4. On a fresh container, 200 parallel connections send 20,000 requests without a credential, then 2,000 logins with a wrong password and bodies of 64 KB, then 200 connections that send their body very slowly for 30 seconds. The app is never killed, and a valid tool call works during and after each of them, within 5 seconds.
5. Criteria 3 and 4 also hold with the app limited to 1 CPU.
6. The app becomes healthy within 60 seconds with 1 CPU and the memory limit.
7. The memory of both containers after start, under load and 1 minute after it is in the report.
8. The database stays within its limit in all of these runs, and no query fails.
9. `scripts/claude-test.sh start --local` works on a clean checkout, a second `start` is harmless, `status` shows the numbers, and `stop` removes everything it created. A running normal stack with the project name `sammich` is not affected; show this with both running at once.
10. No password or token appears in the output of the script on macOS, in process arguments or in the logs. The access log contains the listed fields and nothing else.
11. `docker compose -f compose.yaml -f compose.claude-test.yaml config` is valid, and the image of the tunnel starts with `--version`.
12. Tests cover `UNDERWEIGHT` on both sides of 18.5, and that `GAIN` does not return it.
13. `actionlint`'s image reports nothing for the scripts with `shellcheck`, and the `stack` job of CI still works with the new limits.

## 6. Branch and commands

Work in the main checkout on branch `task/012-memory-and-test-setup`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Generate the passwords for your local `.env` yourself and never print them or a token. Afterwards remove all stacks and volumes you created, your `.env` and `.env.claude-test`.

## 7. Report

Write `docs/reports/012-memory-and-test-setup.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **Cause and fix:** the memory table and each setting with its reason
3. **Measurements:** criteria 3 to 8 with numbers, and the smallest limit that still worked
4. **For the hosting decision:** the memory a server needs in total, with system and tunnel or proxy
5. **Setup for the test:** the exact output of `start --local`, `status` and `stop`, without secrets
6. **Test output:** the final lines of `./mvnw verify`
7. **Acceptance criteria:** each number with pass or fail and how you checked it
8. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `012 done` or `012 blocked: <reason>`.
