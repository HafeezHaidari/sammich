# Status

Last updated: 2026-12-29

## Now

Milestone 1: scaffold, Docker Compose, CI, database schema

| Task | State |
|---|---|
| 001 Backend scaffold and Docker Compose | handed over |
| 002 Database schema | not written |
| 003 CI and multi-arch image | not written |

## Next

Milestone 2: services and REST for products, meals and targets, with tests

## Milestones

| # | Content | State |
|---|---|---|
| 1 | Scaffold, Docker Compose, CI, database schema | in progress |
| 2 | Services and REST for products, meals and targets, with tests | open |
| 3 | Authentication, then MCP server, tested from the Claude iPhone app through a temporary HTTPS tunnel. Memory measurement. | open |
| 4 | Hosting decision, deployment, backups | open |
| 5 | iOS Shortcuts, Android HTTP Shortcuts guide, Scriptable widget (parallel with 6) | open |
| 6 | PWA dashboard: today screen first, then history (parallel with 5) | open |
| 7 | Barcode lookup, weight and trends | open |
| 8 | README with setup guides, release | open |

**Milestone 4 is done only when** the app survives a host reboot without manual steps, a nightly database backup is stored on a second device, a restore has been tested, and logging from Claude works over mobile data.

**Milestone 6 includes** testing installation, login and the today screen in iOS Safari, Android Chrome, macOS Safari and Linux Chromium. Emulators are fine where no device is available. The README states what was not tested on real hardware.

## Measurements

Memory use of the full stack: not measured yet (milestone 3)

## Needed from the user

Nothing now. Expected later:

- Task 003: a private GitHub repository for CI
- Milestone 3: tunnel to the internet, connector setup and a test in the Claude iPhone app
- Milestone 4: hosting decision, which may cost money

## Open problems

- Assumed, not confirmed: the "Add custom connector" dialog in Claude offers "API key" or "Request headers". Checked with the iPhone test in milestone 3.
- Tapping the widget probably opens Safari instead of the installed PWA, which would require a second login. No Apple documentation found; test in milestone 5.
- `cloudflared` or another tunnel client is not installed on the development Mac. Needed in milestone 3.

## Post-v1 candidates

- Android widget: minimal Kotlin app in `clients/android-widget/`, reads `GET /api/v1/summary/today` with a read-only token and opens the PWA
- Meal templates stored on the server
