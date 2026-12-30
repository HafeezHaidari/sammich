# Status

Last updated: 2026-12-30

## Now

Milestone 2: services and REST for products, meals and targets, with tests

| Task | State |
|---|---|
| 004 Products, errors and log hygiene | merged |
| 005 Timezone, targets and days | handed over |
| 006 Logging meals with idempotency | not written |
| 007 Editing and deleting entries | not written |

## Next

Milestone 3: authentication, then the MCP server

## Milestones

| # | Content | State |
|---|---|---|
| 1 | Scaffold, Docker Compose, CI, database schema (tasks 001 to 003) | done 2026-12-30 |
| 2 | Services and REST for products, meals and targets, with tests | in progress |
| 3 | Authentication, then MCP server, tested from the Claude iPhone app through a temporary HTTPS tunnel. Memory measurement. | open |
| 4 | Hosting decision, deployment, backups | open |
| 5 | iOS Shortcuts, Android HTTP Shortcuts guide, Scriptable widget (parallel with 6) | open |
| 6 | PWA dashboard: today screen first, then history (parallel with 5) | open |
| 7 | Barcode lookup, weight and trends | open |
| 8 | README with setup guides, release | open |

**Milestone 4 is done only when** the app survives a host reboot without manual steps, a nightly database backup is stored on a second device, a restore has been tested, and logging from Claude works over mobile data.

**Milestone 6 includes** testing installation, login and the today screen in iOS Safari, Android Chrome, macOS Safari and Linux Chromium. Emulators are fine where no device is available. The README states what was not tested on real hardware.

## Measurements

Memory use of the full stack: to be measured in milestone 3.

First reference, 2026-12-30, empty application after startup on arm64, no container limit: app 411 MiB, database 42 MiB. Without a limit the JVM sizes its heap for the whole Docker VM, so this is not a minimum.

## Needed from the user

Nothing now.

Expected later:

- Milestone 3: tunnel to the internet, connector setup and a test in the Claude iPhone app
- Milestone 4: hosting decision, which may cost money

## Open problems

- Assumed, not confirmed: the "Add custom connector" dialog in Claude offers "API key" or "Request headers". Checked with the iPhone test in milestone 3.
- Tapping the widget probably opens Safari instead of the installed PWA, which would require a second login. No Apple documentation found; test in milestone 5.
- Milestone 3 must limit the size of request bodies. A 20 MB body is currently read completely, which matters for the login endpoint because it has no authentication.
- Milestone 3 must check that MCP tool calls reject unknown fields and keep numbers exact. `JsonFields` covers only REST.
- Milestone 3 must adapt the CI check that expects 404 for the health endpoint on the app port, if authentication answers with 401.
- Publishing to GHCR has not run yet. Check image, labels and visibility with the first `v*` tag in milestone 4.
- `compose.yaml` sets no memory limit, so the JVM takes 60% of all Docker memory as its maximum heap. Set a limit after the measurement in milestone 3.
- Commits contain the user's real e-mail address. Settle this before the repository becomes public.
- `cloudflared` or another tunnel client is not installed on the development Mac. Needed in milestone 3.

## Post-v1 candidates

- Android widget: minimal Kotlin app in `clients/android-widget/`, reads `GET /api/v1/summary/today` with a read-only token and opens the PWA
- Meal templates stored on the server
