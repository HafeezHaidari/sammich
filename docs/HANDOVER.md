# Handover

Snapshot of 2026-12-31, after the first review of 025. Its correction is handed over. Read `OVERSEER.md` first, then this file. On the user's computer, `local/INSTANCE.md` describes the user's installation.

## State

- **Milestones 1 to 3** are done and tagged. **4** works on a real installation, but its last checks are open. **5** has the widget and the guides for quick logging, but nothing of it was tried on a phone. **6** has the today screen, editing, targets, tokens and the new design.
- **Last task:** [024](tasks/024-quick-logging.md), quick logging on both phones. Reviewed and merged.
- **Current task:** [025](tasks/025-history.md), history in the dashboard. Built and reviewed, but CI failed. The correction in section 8 of the task was handed over on 2026-12-31. See "025 in detail".
- **Then:** see "Next" in `STATUS.md`
- **Tasks with a worker:** 025, as soon as the user has passed it on. Look at the branch before issuing anything else.
- **Tags:** `milestone-1`, `milestone-2`, `milestone-3`, `pre-cleanup` before the first cleanup, `pre-cleanup-2` before the second

## Open branches and worktrees

`task/025-history` in `.claude/worktrees/025-history`, also on GitHub, reviewed up to `2057ddb`. Not merged.

## 025 in detail

**State:** the first review read the whole diff and found no mistake in the page. CI run 52938795960 failed: the new test for fonts that arrive late depends on the fonts of the computer and failed on GitHub in both browsers, and one part of the end-to-end tests was stopped after 30 minutes, 18 of them for a slow package server.

**Look at this in the second review:** only the commits after `2057ddb`, against section 8 of the task. Then push the branch. **CI has to pass completely**, and each part should stay well below 45 minutes. `gh run watch` ends with code 0 also after a failure, so read the result.

**Prepared for after the merge,** in `local/after-025/` on the user's computer: `documents.patch` with the changes of all documents, among them the contract for offline use, and `026-install-and-offline.md`, the next task. In the patch, replace `E2E_TIMES`, and add the correction. The patch was made on `0dc692d`, so parts of `STATUS.md`, `HANDOVER.md` and `INDEX.md` have to be merged by hand.

**Already checked by the overseer:** lint, types, unit tests and build, and a throwaway stack in the timezone `Pacific/Marquesas` during its real midnight: four open pages changed correctly, each with one load. With Chromium's real page cache, a week and a day load again after going back, the today screen does not, which is older than 025. No meal in the logs.

**Points of the first review:**

- Editing must exist only once, and the tests of the today screen must pass unchanged.
- Dates: device and server in different timezones, New Year, clock changes, and midnight while the page is open.
- A slow answer must not appear under another week or day.
- No sum or average is calculated in the browser.
- Part 1, the test that fails sometimes: the measurement on Linux has to justify what was changed. A longer wait alone is not a reason.
- The duration of the end-to-end tests in CI. The slowest part took 17 minutes for 023, and the limit is 30.

**After the merge**, the next task is installing the dashboard and using it offline.

**Checked for 024 by the overseer:** the guide, the scripts and tests, 383 tests of the clients, CI, and a throwaway stack. The unchanged scripts and the texts of the iPhone guide got the promised answers: 200, 201, the same key again, a duplicate, an amount as text, a wrong ID, 401, 403 and 429, and `1,5` was stored as 1.5. The functions of the app HTTP Shortcuts were compared with its source code: scope of "Global Scripting", key of `showSelection`, cancelled dialogs, `Content-Type`, and answers without a connection. **Not repeated:** the shortcuts in Apple's simulator.

## Pending user actions

None of them blocks the next task. The exact commands for the user's device are in `local/INSTANCE.md`.

1. **Remove the access log of the test** and the test entries, see "Clean up" in [the guide](guides/test-with-claude.md).
2. **Update the installation:** copy `deploy/` over, `scripts/send-image.sh`, `./sammich.sh update`. It brings editing, targets, the tokens page, the new design, limits for the logs, and connecting AI apps with OAuth. Tokens of the kind `CLAUDE` are renamed to `ASSISTANT` and keep working. Commands need the new name.
3. **Set up the daily copy of the backups** on a second device with [the guide](guides/self-hosting.md#copies-on-a-second-device).
4. **Restart the device once**, then run `./sammich.sh check` and `./sammich.sh verify-backup`.
5. **Test the widget on the iPhone** with [the guide](guides/ios-widget.md) and the checklist in [report 018](reports/018-ios-widget.md). It needs the updated installation.
6. **Connect Claude with OAuth** after the update, with [the guide](guides/connect-ai-apps.md#claude). It is the first test with a real app. The connector with the token can stay until it works.
7. **Try quick logging on the iPhone** with [the guide](guides/quick-logging.md) and the checklist in [report 024](reports/024-quick-logging.md). It works with every version that has tokens. Building the first shortcut takes about 30 minutes.
8. **Later:** decide whether the repository and the images become public. Others can install Sammich only then. Before that, read the last section of `local/INSTANCE.md`.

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
| `dashboard/` | `npm run e2e -- --project='chromium-*'`, the same with `webkit-*` | end-to-end tests with their own stack, about 13 minutes each. Four parts at once take 7 to 9 minutes: `E2E_STACK=1` to `4`, each browser with `--fully-parallel --shard=1/2` and `2/2`. |
| root | `docker compose up --build -d --wait` | development stack at <http://localhost:8080>, needs `.env` |
| root | `docker compose -p sammich-check up --build -d --wait` | the same as a throwaway copy. Do it in a fresh clone with its own `.env` and another `SAMMICH_HTTP_PORT`, and remove it with `docker compose -p sammich-check down --volumes`. |
| root | `SAMMICH_TOKEN=… scripts/load-test.py load flood logins slow` | load test, only for a throwaway stack. The token has the kind `ASSISTANT`. |
| root | `deploy/tests/compare-compose.sh` | compares both Compose files |
| root | `docker run --rm -v "$PWD:/w:ro" -w /w koalaman/shellcheck:stable deploy/*.sh deploy/tests/*.sh scripts/*.sh` | checks the scripts |
| `deploy/` | `./sammich.sh help` | everything for a permanent installation |

To install a throwaway copy of `deploy/`: copy the folder, run `setup`, set `SAMMICH_VERSION`, `SAMMICH_IMAGE`, `SAMMICH_HTTP_PORT` and `SAMMICH_NETWORK` in its `.env`, and add `COMPOSE_PROJECT_NAME=sammich-check`.

**Last results**, on 2026-12-30:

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
