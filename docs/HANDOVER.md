# Handover

Snapshot of 2026-12-30 for the next overseer, after the third handover. 020 is merged, 022 is handed over. Read `OVERSEER.md` first, then this file. On the user's computer, `local/INSTANCE.md` describes the user's installation.

## State

- **Milestones 1 to 3** are done and tagged. **4** works on a real installation, but its last checks are open. **5** has the widget. **6** has the today screen, editing, targets, tokens and the new design.
- **Last task:** [020](tasks/020-new-design.md), the new design. Reviewed and merged.
- **Current task:** [022](tasks/022-oauth-app-limits.md), handed over on 2026-12-30. It corrects two limits of [021](tasks/021-any-ai-app.md) on the same branch, see "021 and 022 in detail".
- **Then:** see "Next" in `STATUS.md`
- **Tasks with a worker:** 022, as soon as the user has passed it on. Look at the branch before issuing anything else.
- **Tags:** `milestone-1`, `milestone-2`, `milestone-3`, `pre-cleanup` before the first cleanup, `pre-cleanup-2` before the second

## Open branches and worktrees

| Branch | Worktree | State |
|---|---|---|
| `task/021-any-ai-app`, on GitHub only up to `dd72f76` | `.claude/worktrees/021-any-ai-app` | 021 is complete there, up to `dd72f76`. Then `main` was merged into it, so that the worker of 022 has the current documents. **Keep both.** The reports of 021 and 022 are only there. |

## 021 and 022 in detail

**021 was checked by the overseer:** report, the code of the login and of `/mcp`, the migration and the settings, `./mvnw verify` with 1362 tests, `compare-compose.sh`, and CI, where all jobs passed. **Not repeated:** the runs with the official SDK and the MCP Inspector, the flood and the load test, which the report describes.

**Why it is not merged:** criterion 4 failed. Google names 6 redirect addresses for Gemini, and the contract allowed 5. That was a mistake of the overseer. `ARCHITECTURE.md` is corrected, and 022 brings the code in line with it. `V2__add_oauth.sql` can be edited only until the merge.

**Look at this in the review of 022:**

- Replacing waiting apps makes a race possible that hardly existed before: an app is removed between being found and storing its request. That must be a 400, never a 500 and never a link to a request that does not exist.
- The order of locks. 021 had a deadlock there.
- Nothing but the constraint for the number of addresses changed in the migration.

**With the merge**, the overseer updates `ARCHITECTURE.md` with the section "For the architecture document" of report 021: three tables (now 1 to 10 addresses), `SAMMICH_ALLOWED_ORIGINS`, the format of the errors, the exceptions without a login. The note "OAuth is not in `main` yet" gets shorter, and `INDEX.md` gets the guide and moves 021 and 022 to the finished tasks.

## Pending user actions

None of them blocks the next task. The exact commands for the user's device are in `local/INSTANCE.md`.

1. **Remove the access log of the test** and the test entries, see "Clean up" in [the guide](guides/test-with-claude.md).
2. **Update the installation:** copy `deploy/` over, `scripts/send-image.sh`, `./sammich.sh update`. It brings editing, targets, the tokens page, the new design and limits for the logs.
3. **Set up the daily copy of the backups** on a second device with [the guide](guides/self-hosting.md#copies-on-a-second-device).
4. **Restart the device once**, then run `./sammich.sh check` and `./sammich.sh verify-backup`.
5. **Test the widget on the iPhone** with [the guide](guides/ios-widget.md) and the checklist in [report 018](reports/018-ios-widget.md). It needs the updated installation.
6. **Later:** decide whether the repository and the images become public. Others can install Sammich only then. Before that, read the last section of `local/INSTANCE.md`.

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
| `clients/ios-widget/` | `node --test` | tests of the widget, Node 24, nothing to install |
| `dashboard/` | `npx playwright install chromium webkit` | the browsers for the tests. macOS can delete them from its cache. |
| `dashboard/` | `npm run e2e -- --project='chromium-*'`, the same with `webkit-*` | end-to-end tests with their own stack, about 13 minutes each. Four parts at once take 7 to 9 minutes: `E2E_STACK=1` to `4`, each browser with `--fully-parallel --shard=1/2` and `2/2`. |
| root | `docker compose up --build -d --wait` | development stack at <http://localhost:8080>, needs `.env` |
| root | `docker compose -p sammich-check up --build -d --wait` | the same as a throwaway copy. Do it in a fresh clone with its own `.env` and another `SAMMICH_HTTP_PORT`, and remove it with `docker compose -p sammich-check down --volumes`. |
| root | `SAMMICH_TOKEN=… scripts/load-test.py load flood logins slow` | load test, only for a throwaway stack. The token has the kind `CLAUDE`. |
| root | `deploy/tests/compare-compose.sh` | compares both Compose files |
| root | `docker run --rm -v "$PWD:/w:ro" -w /w koalaman/shellcheck:stable deploy/*.sh deploy/tests/*.sh scripts/*.sh` | checks the scripts |
| `deploy/` | `./sammich.sh help` | everything for a permanent installation |

To install a throwaway copy of `deploy/`: copy the folder, run `setup`, set `SAMMICH_VERSION`, `SAMMICH_IMAGE`, `SAMMICH_HTTP_PORT` and `SAMMICH_NETWORK` in its `.env`, and add `COMPOSE_PROJECT_NAME=sammich-check`.

**Last results**, on 2026-12-30:

- **Third handover:** on `main` 1099 backend tests, lint, types, 210 unit tests and the build of the dashboard, 221 tests of the widget, `compare-compose.sh` and `shellcheck`. On the branch of 021, 1362 backend tests. The end-to-end tests ran only in CI.
- **Before that, `main` in a fresh clone with its own stack `sammich-check`:** 1099 backend tests, lint, types, 210 unit tests and the build of the dashboard, 221 tests of the widget. In the stack: pages, login, tokens, all nine tools listed, saving, searching and logging through MCP, the request of the widget, and no name or token in the log.
- **End-to-end tests** of the same dashboard: 1065 passed, 3 skipped as intended, because only Chromium can simulate the safe areas of an iPhone.
- **CI:** can fail for reasons outside of the project. On 2026-12-30, a download of the browser took 26 of the 30 minutes that the job has. `gh run rerun <id> --failed` repeats only that job.

## Cleanup

**Second cleanup, 2026-12-30.** Removed: the merged branch and worktree of 020, build output, and two unused imports. Nothing else was unused. Details of the user's installation moved from the documents to `local/INSTANCE.md`.

**Cleanup candidates**, kept because other projects might use them, because they are needed again soon, or because they are history:

- The branch and worktree of 021, only after the merge of 022
- Docker images: `cloudflare/cloudflared:2026.12.2`, `debian:trixie`, `debian:bookworm`, `debian:13-slim`, `koalaman/shellcheck`
- Docker images that development needs: `postgres:18`, `eclipse-temurin:25-jdk` and `25-jre`, `node:24-slim`, `testcontainers/ryuk`
- Docker's build cache, which is shared by all projects. All other images and containers belong to other projects.
- The tags `pre-cleanup` and `pre-cleanup-2`, once nobody needs the old states any more
- `docs/HOSTING.md`, which is superseded
- `docs/reports/014/`: 30 screenshots with 1 MB of the old design. They are part of a report, so they stayed.
