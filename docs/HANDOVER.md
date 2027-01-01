# Handover

Snapshot of 2027-01-01, after the release of 1.0.0. 030 and 031 are handed over, 032 is written. Read `OVERSEER.md` first, then this file. On the user's computer, `local/INSTANCE.md` describes the user's installation.

## State

- **Version 1.0.0** is released, with a public repository and image. All milestones are done, except that nobody has tried the dashboard on Android (milestone 6).
- **The user has done all checks** on the own devices and installation, as said on 2026-12-31. The dashboard was not tried on Android.
- **Now:** several people per installation, and quick logging without setup. Both were requested by the user, and so was the second design with its features. See "Next" in `STATUS.md` and "Several people" in `DECISIONS.md`.
- **Tasks with a worker:** [030](tasks/030-data-per-person.md) and [031](tasks/031-log-in-dashboard.md), as soon as the user has passed them on. They can run at the same time, because one changes `backend/` and the other `dashboard/`. Look at the branches before issuing anything else.
- **Tags:** `milestone-1` to `milestone-5`, `milestone-7`, `v1.0.0`, `pre-cleanup` before the first cleanup, `pre-cleanup-2` before the second

## Open branches and worktrees

None, until the workers create `task/030-data-per-person` and `task/031-log-in-dashboard` in `.claude/worktrees/`.

## 030 and 031 in detail

**030, look at this in the review:**

- Read `V4` line by line. It changes real data and can never be edited after the merge. Try it on a copy of an invented database with the image of 1.0.0 before, and with the restore of `deploy/` as the way back.
- Search every SQL statement for the person. The test that takes the lists of endpoints and tools from the application must really fail for a new one.
- The last use of a product is personal: `search_products` must not tell when somebody else has eaten something.
- `V4` must have all that 032 needs, above all `password_hash`.

**031, look at this in the review:**

- A lost answer, a double tap and "Undo" on a throwaway stack
- The answer of an older search that arrives later
- The dashboard still calculates nothing.

**Whichever is merged second:** merge `main` into it first and let CI run on the result.

**032** is handed over after the merge of 031. In the review, compare it with the pictures in both modes, and look at the contrast above the glows and at scrolling with many entries.

**Plan for the task about people:** `GET /me`, `PATCH /me` (name), `PUT /me/password` (not for the owner), and only for the owner `GET`, `POST` and `DELETE /people` and `POST /people/{id}/password`. The server makes the first password and shows it once. Login with `{"name", "password"}`; without a name, it is the owner, so `create-token.sh` and older dashboards keep working. Slow hash for the passwords, the same time for unknown names. Removing a person deletes the diary, after a clear question. A changed password ends the other sessions.

## Release

**1.0.0 was released on 2026-12-31.** The user had decided to make repository and image public. Before that, all commits and the logs of all 49 runs of CI were searched: no keys, tokens, passwords, real addresses or details from `local/INSTANCE.md` apart from those listed there. Private reports of security problems are turned on. The image is public without a further step, and an installation from GitHub without any login worked.

**For the next version:**

1. A worker or the overseer sets the version in `backend/pom.xml`, `dashboard/package.json` and its lockfile, and `CHANGELOG.md` gets a section.
2. The version in "Installation" of `guides/self-hosting.md` changes in all places.
3. After CI passed on `main`: `git tag -a v<version>` and push it. CI tests again and publishes, about 15 minutes.
4. Install once from GitHub without a login, with an empty `DOCKER_CONFIG`.

## Pending user actions

- **Android, optional:** try the dashboard once on a real phone, or accept Google's licence `android-sdk-arm-dbt-license` for an emulator. Until then, the README says that Android was not tested.

## Deployment

- **The user's installation** is described only in `local/INSTANCE.md`. Never test against it, also not through the connector "Sammich", which can be active in a session of Claude Code.
- **Repository:** public, `HafeezHaidari/sammich` on GitHub. CI runs for `main` and `task/**`, but not if only documents changed.
- **Images:** `ghcr.io/hafeezhaidari/sammich`, public, for amd64 and arm64. Only a tag `v*` publishes. `scripts/send-image.sh <user@host>` builds an own image and sends it.
- **Secrets:** those of an installation are in the `.env` next to `sammich.sh`, those of development in a `.env` in the root, which does not exist at the moment. Both are ignored by Git. The owner password also belongs in the password manager. Client tokens are shown once and stored only as hashes.
- **Checked with throwaway installations** on 2026-12-30: installation from `deploy/` alone, backup, `verify-backup`, restore of a deleted meal, a broken update and the way back, a good update, no password or meal name in the logs, and `send-image.sh` with a local stand-in for SSH. That was after 015. `deploy/` has only got limits for the logs since.
- **Never tested:** the daily jobs on the second device. Details in [report 015](reports/015-deployment.md).

## Known bugs

- None that is urgent.

The complete list, with accepted limits, is in `STATUS.md` under "Open problems".

## Failed approaches

| Approach | Why it failed |
|---|---|
| Cloudflare Quick Tunnel for the test with Claude | Cloudflare handed out addresses that did not exist in its own DNS, also for its own test page. Replaced by Tailscale Funnel on a permanent installation. |
| Smaller heap against the memory problem | The cause was glibc, which keeps freed memory in many arenas. `MALLOC_ARENA_MAX=2` solved it. |
| Platform threads | 200 slow clients blocked every other request. Virtual threads solved it. |
| G1 as garbage collector | needs about 50 MB for itself. The serial collector is enough. |
| Rounding the number of servings first | A third of 150 g became 49.5 g. Only the resulting amount is rounded. |
| First formula for the check of labels | counted polyols twice, because EU labels include them in carbs |
| PostgreSQL's `%` operator for the search | misses products with a brand. Word similarity from 0.45 plus "contains" works. |
| A package named `target` | `.gitignore` excluded it. Now only `/backend/target/` is ignored, and the package is `targets`. |
| At most 5 redirect addresses per app (021) | Google names 6 for Gemini. A limit in a contract needs a look at the page of every provider first. |
| Refusing new apps while 100 are waiting (021) | One stranger could block all new connections for a day. |
| `devices:` in a Compose file | Docker cannot create device nodes in an unprivileged LXC container, so the app did not start. `volumes:` works. |
| Plain `@font-face` in the dashboard | Next.js added a `preconnect`, which WebKit reports in the console. `next/font/local` works. |
| `scroll-margin` alone against covered controls | WebKit ignores it for the Tab key. A small script in `Screen` scrolls. |

## Assumptions

- Tailscale Funnel passes on the client's address. This comes from its source code. `./sammich.sh check --address` tests it.
- 1 GB of memory is enough for a server. This was calculated, not tested.
- "Activity data as a post-v1 feature, together with `log_weight`" means that both come after v1. So milestone 7 only has the barcode lookup.
- Mistral's redirect address is not documented. The tests of 021 use an assumed one.
- Gemini registers six complete addresses. Google's page writes them with `*` at the end. If it really sends the `*`, it cannot connect, because addresses are compared exactly.

## Commands

| Where | Command | Purpose |
|---|---|---|
| `backend/` | `./mvnw verify` | build and all tests, one to two minutes. Docker must run. |
| `dashboard/` | `npm install --prefix "$TMPDIR/sammich-node" node@24`, then `export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"` | Node 24 without changing the system. Check `node -v` first. |
| `dashboard/` | `npm ci && npm run lint && npm run typecheck && npm test && npm run build` | all checks without a browser, Node 24 |
| `clients/ios-widget/`, `clients/ios-shortcuts/`, `clients/android-http-shortcuts/` | `node --test` | tests of the clients, Node 24, nothing to install |
| `dashboard/` | `npx playwright install chromium webkit` | the browsers for the tests. macOS can delete them from its cache. |
| `dashboard/` | `npm run e2e -- --project='chromium-*'`, the same with `webkit-*` | end-to-end tests with their own stack, about 13 minutes each. Up to four parts can run at once with different numbers in `E2E_STACK`: `--fully-parallel` and `--shard=1/3` to `3/3` per browser, about 20 minutes for all. |
| root | `docker compose up --build -d --wait` | development stack at <http://localhost:8080>, needs `.env` |
| root | `docker compose -p sammich-check up --build -d --wait` | the same as a throwaway copy. Do it in a fresh clone with its own `.env` and another `SAMMICH_HTTP_PORT`, and remove it with `docker compose -p sammich-check down --volumes`. |
| root | `SAMMICH_TOKEN=… scripts/load-test.py load flood logins slow` | load test, only for a throwaway stack. The token has the kind `ASSISTANT`. |
| root | `deploy/tests/compare-compose.sh` | compares both Compose files |
| root | `docker run --rm -v "$PWD:/w:ro" -w /w koalaman/shellcheck:stable deploy/*.sh deploy/tests/*.sh scripts/*.sh` | checks the scripts |
| `deploy/` | `./sammich.sh help` | everything for a permanent installation |

To install a throwaway copy of `deploy/`: copy the folder, run `setup`, set `SAMMICH_VERSION`, `SAMMICH_IMAGE`, `SAMMICH_HTTP_PORT` and `SAMMICH_NETWORK` in its `.env`, and add `COMPOSE_PROJECT_NAME=sammich-check`.

**Last results**, on 2026-12-30 and 31:

- **After 029:** CI with all jobs, and an installation from a copy of `deploy/` with setup, start, backup and `verify-backup`.
- **After 028:** CI with all jobs, 1463 backend tests.
- **After 027:** lint, types, 359 unit tests and build of the dashboard, and CI with all jobs.
- **After 026:** lint, types, 359 unit tests and build of the dashboard, 1378 backend tests, and CI with all jobs. The slowest part took 19 minutes on GitHub, 17.5 of them for its tests.
- **After 025:** lint, types, 313 unit tests and build of the dashboard, and CI with all jobs. The slowest part took 19 minutes on GitHub, 17 of them for its tests.
- **After 024:** 383 tests of the clients, and CI with all jobs. One end-to-end job needed a second run, see "To check later" in `STATUS.md`.
- **After 023:** 1373 backend tests, and CI with all jobs for the branch, including the end-to-end tests. It also checked the dashboard, the widget, the scripts and both Compose files.
- **Before that, `main` in a fresh clone with its own stack `sammich-check`:** 1099 backend tests, lint, types, 210 unit tests and the build of the dashboard, 221 tests of the widget. In the stack: pages, login, tokens, all tools listed, saving, searching and logging through MCP, the request of the widget, and no name or token in the log.
- **End-to-end tests** of the same dashboard: 1065 passed, 3 skipped as intended, because only Chromium can simulate the safe areas of an iPhone.
- **CI:** can fail for reasons outside of the project. On 2026-12-30, a download of the browser took 26 of the 30 minutes that the job has. `gh run rerun <id> --failed` repeats only that job.

## Cleanup

**Second cleanup, 2026-12-30.** Removed: the merged branch and worktree of 020, build output, and two unused imports. Nothing else was unused. Details of the user's installation moved from the documents to `local/INSTANCE.md`.

**Cleanup candidates**, kept because other projects might use them, because they are needed again soon, or because they are history:

- Docker images: `cloudflare/cloudflared:2026.12.2`, `debian:trixie`, `debian:bookworm`, `debian:13-slim`, `koalaman/shellcheck`
- Docker images that development needs: `postgres:18`, `eclipse-temurin:25-jdk` and `25-jre`, `node:24-slim`, `testcontainers/ryuk`
- Docker's build cache, which is shared by all projects. All other images and containers belong to other projects.
- The tags `pre-cleanup` and `pre-cleanup-2`, once nobody needs the old states any more
- `docs/HOSTING.md`, which is superseded
- `docs/reports/014/`: 30 screenshots with 1 MB of the old design. They are part of a report, so they stayed.
