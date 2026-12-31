# Handover

Snapshot of 2026-12-31, after the merge of 028. 029 is handed over. Read `OVERSEER.md` first, then this file. On the user's computer, `local/INSTANCE.md` describes the user's installation.

## State

- **Milestones 1 to 3** are done and tagged. **4** works on a real installation, but its last checks are open. **5** has the widget and the guides for quick logging, but nothing of it was tried on a phone. **6** has the today screen, editing, targets, tokens, the new design, the history, installation and offline use, tested in simulators of iOS and on Linux. Android and Safari on the Mac are open. **7** is done and tagged. **8** is task 029 and the release.
- **Last task:** [028](tasks/028-barcode-lookup.md), looking up a barcode in Open Food Facts. Reviewed and merged without a correction.
- **Current task:** [029](tasks/029-prepare-release.md), preparing version 1.0.0, handed over on 2026-12-31. See "029 in detail".
- **Then:** see "Next" in `STATUS.md`
- **Tasks with a worker:** 029, as soon as the user has passed it on. Look at the branch before issuing anything else.
- **Tags:** `milestone-1`, `milestone-2`, `milestone-3`, `milestone-7`, `pre-cleanup` before the first cleanup, `pre-cleanup-2` before the second

## Open branches and worktrees

None, until the worker of 029 creates `task/029-prepare-release` in `.claude/worktrees/029-prepare-release`.

## 029 in detail

**Look at this in the review:**

- Read the README like a stranger. Is everything true, above all what was not tested? Is it below 100 lines?
- No fact was lost: compare the list "old section: new place" with the old README.
- Pictures: invented data, sharp, no password or token.
- The version check in CI: a wrong tag must fail before the login to the registry.
- Install once from the guide alone with a throwaway copy of `deploy/`, see below.

**Checked for 028 by the overseer:** the code, the names of all tests, and CI with all jobs. In the image: five real barcodes, four of them saved unchanged, and an unknown one. Own hostile server with ten kinds of answers (endless body, endless headers, a slow one, silence, `1e999999999`, 200,000 digits, deep nesting, redirect, garbage, half an answer): the longest took 5.01 seconds. With a dead DNS also 5 seconds, while `get_day` answered in 0.03. The app used 220 MiB before and 227 MiB after 20 lookups with up to 240 KB. No barcode or name in the logs.

## Release

**The user decided on 2026-12-31 that the repository and the image become public** after 029 is merged. Order:

1. The overseer reviews and merges 029, and CI passes on `main`.
2. The overseer searches the commits of 029 for private data. All 133 commits before it were searched on 2026-12-31: no keys, tokens, passwords, real addresses or details from `local/INSTANCE.md` apart from those listed there. The commits show the user's name and GitHub's `noreply` address.
3. The overseer makes the repository public with `gh repo edit --visibility public --accept-visibility-change-consequences`, and turns on private reports of security problems.
4. The overseer pushes the tag `v1.0.0`. CI publishes the image.
5. **The user** makes the package `sammich` public, because GitHub offers this only on its website: package page, "Package settings", "Change visibility".
6. The overseer installs once from the guide with the public image, without a login to the registry.
7. Afterwards, in a small task: the address of the repository in the `User-Agent` of the barcode lookup, and "not published yet" out of the guides.

## Pending user actions

None of them blocks the next task. The exact commands for the user's device are in `local/INSTANCE.md`.

1. **Remove the access log of the test** and the test entries, see "Clean up" in [the guide](guides/test-with-claude.md).
2. **Update the installation:** copy `deploy/` over, `scripts/send-image.sh`, `./sammich.sh update`. It brings editing, targets, the tokens page, the new design, limits for the logs, connecting AI apps with OAuth, the history, and the dashboard as an app. Tokens of the kind `CLAUDE` are renamed to `ASSISTANT` and keep working. Commands need the new name.
3. **Set up the daily copy of the backups** on a second device with [the guide](guides/self-hosting.md#copies-on-a-second-device).
4. **Restart the device once**, then run `./sammich.sh check` and `./sammich.sh verify-backup`.
5. **Test the widget on the iPhone** with [the guide](guides/ios-widget.md) and the checklist in [report 018](reports/018-ios-widget.md). It needs the updated installation.
6. **Connect Claude with OAuth** after the update, with [the guide](guides/connect-ai-apps.md#claude). It is the first test with a real app. The connector with the token can stay until it works.
7. **Try quick logging on the iPhone** with [the guide](guides/quick-logging.md) and the checklist in [report 024](reports/024-quick-logging.md). It works with every version that has tokens. Building the first shortcut takes about 30 minutes.
8. **Try the dashboard on the iPhone and in Safari on the Mac** after the update, with the two checklists in [report 027](reports/027-four-platforms.md#checklist-for-the-user).
9. **Android:** either try the dashboard once on a real phone, or accept Google's licence `android-sdk-arm-dbt-license` for an emulator. Until then, the README says that Android was not tested.
10. **After 029:** make the package `sammich` on GitHub public, see "Release", step 5. The overseer says when.

After 1 to 4: tag `milestone-4`.

## Deployment

- **The user's installation** is described only in `local/INSTANCE.md`. Never test against it, also not through the connector "Sammich", which can be active in a session of Claude Code.
- **Repository:** private, `HafeezHaidari/sammich` on GitHub. CI runs for `main` and `task/**`, but not if only documents changed.
- **Images:** none published. Only a tag `v*` publishes to GHCR, and that never ran. Until then `scripts/send-image.sh <user@host>` builds the image and sends it.
- **Secrets:** those of an installation are in the `.env` next to `sammich.sh`, those of development in a `.env` in the root, which does not exist at the moment. Both are ignored by Git. The owner password also belongs in the password manager. Client tokens are shown once and stored only as hashes.
- **Checked with throwaway installations** on 2026-12-30: installation from `deploy/` alone, backup, `verify-backup`, restore of a deleted meal, a broken update and the way back, a good update, no password or meal name in the logs, and `send-image.sh` with a local stand-in for SSH. That was after 015. `deploy/` has only got limits for the logs since.
- **Never tested:** the daily jobs on the second device, and publishing an image. Details in [report 015](reports/015-deployment.md).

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
