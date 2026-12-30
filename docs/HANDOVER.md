# Handover

Snapshot of 2026-12-30 after the merge of tasks 018 and 019. Read `OVERSEER.md` first.

## State

- **Milestones 1 to 3** are done and tagged. **4** is installed, but its last checks are open. **6** has the today screen, editing, targets and tokens. **5** has the widget.
- **Last tasks:** 018 (iOS widget) and 019 (page for tokens), reviewed and merged. The widget was never on an iPhone.
- **Next tasks:** [020](tasks/020-new-design.md), the new design, and [021](tasks/021-any-ai-app.md), the server part for any AI app. Both handed to the user for two workers at the same time. "Design" and "Connecting AI apps" in `ARCHITECTURE.md` describe what is not built yet.
- **Then:** a task for the page `/connect` and for renaming the kind `CLAUDE` to `ASSISTANT`. It needs both.
- **The design** comes from the project "AeroCal Calorie Tracker" in Google Stitch. Its MCP server is set up on the user's Mac only for `claude` started in the home folder.
- **After that:** see "Next" in `STATUS.md`
- **Open branches and worktrees:** none when 020 and 021 were written. The workers create `task/020-new-design` and `task/021-any-ai-app`.
- **Tags:** `milestone-1`, `milestone-2`, `milestone-3`, and `pre-cleanup`, the state before the cleanup of this handover

## Pending user actions

None of them blocks 020 or 021. Asked for on 2026-12-30.

1. **Remove the access log of the test** and the test entries, see "Clean up" in [the guide](guides/test-with-claude.md).
2. **Update the installation** to the version with editing, targets and log limits: copy `deploy/` over, `scripts/send-image.sh`, `./sammich.sh update`.
3. **Set up the daily copy of the backups** on a second device, for example the Mac, with [the guide](guides/self-hosting.md#copies-on-a-second-device).
4. **Restart the device once**, then run `./sammich.sh check` and `./sammich.sh verify-backup`.
5. **Test the widget on the iPhone** with [the guide](guides/ios-widget.md) and the checklist in [report 018](reports/018-ios-widget.md). It needs the updated installation. The colours change with task 020.
6. **Later:** decide whether the repository and the images become public. Others can install Sammich only then.

After 1 to 4: tag `milestone-4`.

## Deployment

- **Sammich is installed on the user's home device**, reachable from the internet, and connected to Claude since 2026-12-30. **Real data can exist there from now on.** Never test against it, and never log in to the device without being asked.
- **The device** runs Sammich in an **unprivileged LXC container**, as the user reported. Docker cannot create device nodes there: `devices:` in a Compose file stops the container from starting, `volumes:` works. The files in `deploy/` use no `devices:`. The installed version is not known.
- **Repository:** private, `HafeezHaidari/sammich` on GitHub. CI runs for `main` and `task/**`, but not if only documents changed.
- **Images:** none published. Only a tag `v*` publishes to GHCR, and that never ran. Until then `scripts/send-image.sh <user@host>` builds the image and sends it.
- **Secrets:** those of the installation are in the `.env` next to `sammich.sh` on the device, those of development in the `.env` in the root. Both are ignored by Git. The owner password also belongs in the user's password manager. Client tokens are shown once and stored only as hashes.

**Checked by the overseer on 2026-12-30**, with the merged code: installation from `deploy/` alone, backup, `verify-backup`, restore of a deleted meal, a broken update and the way back, a good update, no password or meal name in the logs, and `send-image.sh` with a local stand-in for SSH.

**Works on the real device**, according to the test with Claude: installation, public address, all steps of the test. **Never tested:** the daily jobs on the second device. Details in [report 015](reports/015-deployment.md).

## Known bugs

- None that is urgent.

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

- Tailscale Funnel passes on the client's address. This comes from its source code. `./sammich.sh check --address` tests it.
- 1 GB of memory is enough for a server. This was calculated, not tested.

## Commands

| Where | Command | Purpose |
|---|---|---|
| `backend/` | `./mvnw verify` | build and all tests, about one minute. Docker must run. |
| `dashboard/` | `npm install --prefix "$TMPDIR/sammich-node" node@24`, then `export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"` | Node 24 without changing the system. The user's Mac has Node 22. |
| `dashboard/` | `npm ci && npm run lint && npm run typecheck && npm test && npm run build` | all checks without a browser, Node 24 |
| `clients/ios-widget/` | `node --test` | tests of the widget, Node 24, nothing to install |
| `dashboard/` | `npx playwright install chromium webkit` | the browsers for the tests. macOS can delete them from its cache. |
| `dashboard/` | `npm run e2e -- --project='chromium-*'`, the same with `webkit-*` | end-to-end tests with their own stack, about 9 minutes each. Four parts at once take 5 minutes: `E2E_STACK=1` to `4`, each browser with `--fully-parallel --shard=1/2` and `2/2`. |
| root | `docker compose up --build -d --wait` | development stack at <http://localhost:8080>, needs `.env` |
| root | `docker compose -p sammich-check up --build -d --wait` | the same as a throwaway copy. Do it in a fresh clone with its own `.env` and another `SAMMICH_HTTP_PORT`, and remove it with `docker compose -p sammich-check down --volumes`. |
| root | `SAMMICH_TOKEN=… scripts/load-test.py load flood logins slow` | load test, only for a throwaway stack. The token has the kind `CLAUDE`. |
| root | `deploy/tests/compare-compose.sh` | compares both Compose files |
| root | `docker run --rm -v "$PWD:/w:ro" -w /w koalaman/shellcheck:stable deploy/*.sh deploy/tests/*.sh scripts/*.sh` | checks the scripts |
| `deploy/` | `./sammich.sh help` | everything for a permanent installation |

To install a throwaway copy of `deploy/`: copy the folder, run `setup`, set `SAMMICH_VERSION`, `SAMMICH_IMAGE`, `SAMMICH_HTTP_PORT` and `SAMMICH_NETWORK` in its `.env`, and add `COMPOSE_PROJECT_NAME=sammich-check`.

**Last results**, on 2026-12-30 with 018 and 019 merged: lint, types, 130 unit tests and the build of the dashboard, all 900 end-to-end tests, and 221 tests of the widget pass. The backend has not changed since its 1099 tests passed.

## Cleanup

**Removed on 2026-12-30:** `scripts/claude-test.sh`, `compose.claude-test.yaml`, the branches and worktrees of 014 and 015, build output, and two old images. No source code was unused.

**Cleanup candidates**, kept because other projects might use them or because they are needed again soon:

- Docker images: `cloudflare/cloudflared:2026.12.2`, `rhysd/actionlint`, `debian:trixie`, `debian:bookworm`, `debian:13-slim`, `koalaman/shellcheck`
- Docker images that development needs: `postgres:18`, `eclipse-temurin:25-jdk` and `25-jre`, `node:24-slim`, `testcontainers/ryuk`
- Docker's build cache, which is shared by all projects
- The tag `pre-cleanup`, once nobody needs the old test setup any more
- `docs/HOSTING.md`, which is superseded
- `docs/reports/014/`: 30 screenshots with 1 MB, not renewed any more. `npm run screenshots` writes to `dashboard/screenshots/`.
