# Handover

Snapshot of 2026-12-30, written by the first overseer and checked and updated by the second one on the same day. Read `OVERSEER.md` first.

## State

- **Milestones 1 and 2** are done and tagged. **3** lacks only the test with Claude on the iPhone (task 013). **4** lacks the installation on the user's device. **6** has its first part.
- **Last tasks:** 014 (dashboard with login and today screen) and 015 (universal deployment and backups), both reviewed and merged.
- **Next task:** [016](tasks/016-dashboard-edit-and-targets.md), edit entries and targets in the dashboard, with the first two problems under "Known bugs". Written and handed to the user for a worker. Its contracts are already in `ARCHITECTURE.md`, so parts of "Dashboard" and the removal of the cookie describe what is not built yet.
- **After that:** see "Next" in `STATUS.md`
- **Open branches and worktrees:** none when 016 was written. The worker creates `task/016-dashboard-edit-and-targets`.
- **Tags:** `milestone-1`, `milestone-2`, and `pre-cleanup`, the state before the cleanup of this handover

## Pending user actions

Ask for these together, once. None of them blocks task 016.

1. **Install Sammich on the home device** with [the guide](guides/self-hosting.md). It needs a Tailscale account, and it makes the login page reachable from the internet. Recommended: Tailscale Funnel, with key expiry turned off. The short version is in [report 015](reports/015-deployment.md), "Steps for the user".
2. **Set up the daily copy of the backups** on a second device, for example the Mac. Same guide.
3. **Do the test with Claude**, task 013, with [its guide](guides/test-with-claude.md). About 15 minutes.
4. **Later:** decide whether the repository and the images become public. Others can install Sammich only then.

After 1 to 3: check that the device survived a reboot, tag `milestone-3` and `milestone-4`.

## Deployment

- **Sammich is not installed anywhere, and nothing is reachable from the internet.** No real data exists yet.
- **Target:** a device in the user's home, which the user calls "Box 4". Its system, processor and memory are not known and were not needed.
- **Repository:** private, `HafeezHaidari/sammich` on GitHub. CI runs for `main` and `task/**`, but not if only documents changed.
- **Images:** none published. Only a tag `v*` publishes to GHCR, and that never ran. Until then `scripts/send-image.sh <user@host>` builds the image and sends it.
- **Secrets:** none exist at the moment. An installation has them in the `.env` next to `sammich.sh`, the one of development in the `.env` in the root. Both are ignored by Git. The owner password also belongs in the user's password manager. Client tokens are shown once and stored only as hashes.

**Checked by the overseer on 2026-12-30**, with the merged code: installation from `deploy/` alone, backup, `verify-backup`, restore of a deleted meal, a broken update and the way back, a good update, no password or meal name in the logs, and `send-image.sh` with a local stand-in for SSH.

**Never tested:** Tailscale after its login link, a real device, real amd64, the daily jobs on the second device. Details in [report 015](reports/015-deployment.md).

## Known bugs

- **An ended session counts as a failed attempt every time the dashboard is opened.** Ten times within 15 minutes block the login.
- **The keyboard test of the dashboard fails in Chromium in about one of ten runs**, because it does not wait for the day. If CI fails only there, run it again. The app is not affected.
- `deploy/` is not checked in CI, although two scripts exist for it.
- Logs of `app` and `db` have no size limit.

The complete list, with accepted limits, is in `STATUS.md` under "Open problems".

## Failed approaches

| Approach | Why it failed |
|---|---|
| Cloudflare Quick Tunnel for the test with Claude | Cloudflare handed out addresses that did not exist in its own DNS, also for its own test page. Replaced by Tailscale Funnel on the real installation. |
| Smaller heap against the memory problem | The cause was glibc, which keeps freed memory in many arenas. `MALLOC_ARENA_MAX=2` solved it. |
| Platform threads | 200 slow clients blocked every other request. Virtual threads solved it. |
| G1 as garbage collector | needs about 50 MB for itself. The serial collector is enough. |
| Rounding the number of servings first | A third of 150 g became 49.5 g. Only the resulting amount is rounded. |
| First formula for the check of labels | counted polyols twice, because EU labels include them in carbs |
| PostgreSQL's `%` operator for the search | misses products with a brand. Word similarity from 0.45 plus "contains" works. |
| A package named `target` | `.gitignore` excluded it. Now only `/backend/target/` is ignored, and the package is `targets`. |

## Assumptions

- The user's Claude account offers "API key" or "Request headers" for custom connectors. If not, OAuth is the fallback.
- Claude sends an `Accept` header that `/mcp` accepts, and as `Origin` nothing, `claude.ai` or `claude.com`.
- Claude falls back to `initialize` if the server does not know protocol version 2026-07-28.
- Tailscale Funnel passes on the client's address. This comes from its source code. `./sammich.sh check --address` tests it.
- 1 GB of memory is enough for a server. This was calculated, not tested.

## Commands

| Where | Command | Purpose |
|---|---|---|
| `backend/` | `./mvnw verify` | build and all tests, about one minute. Docker must run. |
| `dashboard/` | `npm install --prefix "$TMPDIR/sammich-node" node@24`, then `export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"` | Node 24 without changing the system. The user's Mac has Node 22. |
| `dashboard/` | `npm ci && npm run lint && npm run typecheck && npm test && npm run build` | all checks without a browser, Node 24 |
| `dashboard/` | `npm run e2e -- --project='chromium-*'`, the same with `webkit-*` | end-to-end tests with their own stack, 2 to 3 minutes each. `E2E_STACK=2` for the second one lets both run at once. |
| root | `docker compose up --build -d --wait` | development stack at <http://localhost:8080>, needs `.env` |
| root | `docker compose -p sammich-check up --build -d --wait` | the same as a throwaway copy. Do it in a fresh clone with its own `.env` and another `SAMMICH_HTTP_PORT`, and remove it with `docker compose -p sammich-check down --volumes`. |
| root | `SAMMICH_TOKEN=… scripts/load-test.py load flood logins slow` | load test, only for a throwaway stack. The token has the kind `CLAUDE`. |
| root | `deploy/tests/compare-compose.sh` | compares both Compose files |
| root | `docker run --rm -v "$PWD:/w:ro" -w /w koalaman/shellcheck:stable deploy/*.sh deploy/tests/*.sh scripts/*.sh` | checks the scripts |
| `deploy/` | `./sammich.sh help` | everything for a permanent installation |

To install a throwaway copy of `deploy/`: copy the folder, run `setup`, set `SAMMICH_VERSION`, `SAMMICH_IMAGE`, `SAMMICH_HTTP_PORT` and `SAMMICH_NETWORK` in its `.env`, and add `COMPOSE_PROJECT_NAME=sammich-check`.

**Last results**, on 2026-12-30 with the code of `f37d988`: 1086 backend tests, lint, types, 39 unit tests and the build of the dashboard, the comparison of the Compose files and `shellcheck` pass. Of 216 end-to-end tests, 215 passed, and the keyboard test failed once for the reason above.

## Cleanup

**Removed on 2026-12-30:** `scripts/claude-test.sh`, `compose.claude-test.yaml`, the branches and worktrees of 014 and 015, build output, and two old images. No source code was unused.

**Cleanup candidates**, kept because other projects might use them or because they are needed again soon:

- Docker images: `cloudflare/cloudflared:2026.12.2`, `rhysd/actionlint`, `debian:trixie`, `debian:bookworm`, `debian:13-slim`, `koalaman/shellcheck`
- Docker images that development needs: `postgres:18`, `eclipse-temurin:25-jdk` and `25-jre`, `node:24-slim`, `testcontainers/ryuk`
- Docker's build cache, which is shared by all projects
- The tag `pre-cleanup`, once nobody needs the old test setup any more
- `docs/HOSTING.md`, which is superseded
- `docs/reports/014/`: 30 screenshots with 1 MB. `npm run screenshots` overwrites them until task 016 gives it another folder.
