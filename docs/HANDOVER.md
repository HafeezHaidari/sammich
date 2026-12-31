# Handover

Snapshot of 2026-12-31, after the merge of 027. 028 is handed over. Read `OVERSEER.md` first, then this file. On the user's computer, `local/INSTANCE.md` describes the user's installation.

## State

- **Milestones 1 to 3** are done and tagged. **4** works on a real installation, but its last checks are open. **5** has the widget and the guides for quick logging, but nothing of it was tried on a phone. **6** has the today screen, editing, targets, tokens, the new design, the history, installation and offline use, tested in simulators of iOS and on Linux. Android and Safari on the Mac are open. **7** is task 028.
- **Last task:** [027](tasks/027-four-platforms.md), testing the dashboard on the four platforms. Reviewed and merged without a correction.
- **Current task:** [028](tasks/028-barcode-lookup.md), looking up a barcode in Open Food Facts, handed over on 2026-12-31. See "028 in detail".
- **Then:** see "Next" in `STATUS.md`
- **Tasks with a worker:** 028, as soon as the user has passed it on. Look at the branch before issuing anything else.
- **Tags:** `milestone-1`, `milestone-2`, `milestone-3`, `pre-cleanup` before the first cleanup, `pre-cleanup-2` before the second

## Open branches and worktrees

None, until the worker of 028 creates `task/028-barcode-lookup` in `.claude/worktrees/028-barcode-lookup`.

## 028 in detail

**Look at this in the review:**

- The answer of Open Food Facts is hostile input. Try an own server with a slow body, a huge body, a redirect, deep nesting and numbers such as `1e999999999`, and look at memory and time.
- The time limit covers the body too. No connection to the database is held, and no lock that others need.
- No barcode, name or value in the logs, also with `DEBUG`. Only the barcode, the fields and the `User-Agent` are sent.
- A result with `FOUND` can be saved unchanged. Compare a few real products with their packages or the page of the source.
- No test needs the internet, and no dependency was added.
- The texts of the tool: neutral, and clear that nothing was saved.
- **Measure yourself, because the task leaves it out:** the memory of the app container (512 MB) before and after 20 lookups, some at once, and the tool with real barcodes in the image.

**After the merge**, milestone 7 is complete. Milestone 8 follows: README with setup guides, and the release. The address of the repository belongs into the `User-Agent` once it is public.

**Checked for 027 by the overseer:** the whole diff, all ten pictures, lint, types, 359 unit tests, build, and CI with all jobs. In an own simulator with iOS 26.3, Safari stretched a dialog that is a grid to 714 px, and one that is a flex column had 224 px. Every dialog except for the two about targets has exactly the same layout in Chromium as before, at four sizes. Nothing of the worker's simulators, emulator or containers was left. **Not repeated:** its tests of the installed app in the simulators and on Linux, and iOS 18.6, where an own attempt timed out.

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
10. **Later:** decide whether the repository and the images become public. Others can install Sammich only then. Before that, read the last section of `local/INSTANCE.md`.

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

- **After 027:** lint, types, 359 unit tests and build of the dashboard, and CI with all jobs.
- **After 026:** lint, types, 359 unit tests and build of the dashboard, 1378 backend tests, and CI with all jobs. The slowest part took 19 minutes on GitHub, 17.5 of them for its tests.
- **After 025:** lint, types, 313 unit tests and build of the dashboard, and CI with all jobs. The slowest part took 19 minutes on GitHub, 17 of them for its tests.
- **After 024:** 383 tests of the clients, and CI with all jobs. One end-to-end job needed a second run, see "To check later" in `STATUS.md`.
- **After 023:** 1373 backend tests, and CI with all jobs for the branch, including the end-to-end tests. It also checked the dashboard, the widget, the scripts and both Compose files.
- **Before that, `main` in a fresh clone with its own stack `sammich-check`:** 1099 backend tests, lint, types, 210 unit tests and the build of the dashboard, 221 tests of the widget. In the stack: pages, login, tokens, all nine tools listed, saving, searching and logging through MCP, the request of the widget, and no name or token in the log.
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
