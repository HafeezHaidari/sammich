# Status

Last updated: 2026-12-30

## Now

Milestone 3: authentication, then the MCP server

| Task | State |
|---|---|
| 008 Authentication | merged |
| 009 Rate limiting, proxies and size limits | merged |
| 010 MCP server | merged |
| 011 Suggest and plan targets | merged |
| 012 Memory limit and setup for the test with Claude | merged |
| 013 Test with Claude on the iPhone, see `guides/test-with-claude.md` | after task 015, on the home device |
| 014 Dashboard with login and today screen (milestone 6, not blocked) | in progress in its own worktree |
| 015 Universal deployment and backups | handed over |

## Next

Milestone 4: universal deployment and backups, then the installation on the user's home device

## Milestones

| # | Content | State |
|---|---|---|
| 1 | Scaffold, Docker Compose, CI, database schema (tasks 001 to 003) | done 2026-12-30 |
| 2 | Services and REST for products, meals and targets, with tests (tasks 004 to 007) | done 2026-12-30 |
| 3 | Authentication, then MCP server, tested from the Claude iPhone app through a temporary HTTPS tunnel. Memory measurement. | in progress |
| 4 | Hosting decision, deployment, backups | open |
| 5 | iOS Shortcuts, Android HTTP Shortcuts guide, Scriptable widget (parallel with 6) | open |
| 6 | PWA dashboard: today screen first, then history, and a simple form for targets (parallel with 5) | open |
| 7 | Barcode lookup, weight and trends. Compare the weight trend with the logged intake and suggest adjusted targets, never change them automatically. | open |
| 8 | README with setup guides, release | open |

**Milestone 4 is done only when** the app survives a host reboot without manual steps, a nightly database backup is stored on a second device, a restore has been tested, and logging from Claude works over mobile data.

**Milestone 6 includes** testing installation, login and the today screen in iOS Safari, Android Chrome, macOS Safari and Linux Chromium. Emulators are fine where no device is available. The README states what was not tested on real hardware.

## Measurements

Task 012, 2026-12-30, limits of 512 MB (app) and 256 MB (database), arm64: 215 and 83 MiB after start. Highest values under heavy load: 382 and 207 MiB. The review measured 288 and 127 MiB on 1 CPU. Before the fix, the app was killed at 768 MB.

## Needed from the user

Nothing now. After task 015:

- a Tailscale account, and the installation on the home device with the steps from its report
- task 013, the test with Claude, about 15 minutes
- later the decision to make the repository and the images public, so that others can install Sammich

## Open problems

- Assumed, not confirmed: the "Add custom connector" dialog in Claude offers "API key" or "Request headers". Checked with the iPhone test in milestone 3.
- Tapping the widget probably opens Safari instead of the installed PWA, which would require a second login. No Apple documentation found; test in milestone 5.
- Expired and revoked sessions are never removed from the table. Harmless for years; clean up in milestone 6 or later.
- Milestone 4 must set `SAMMICH_TRUSTED_PROXIES` for the chosen proxy or tunnel, see `docs/reports/009-hardening.md`.
- The dashboard must stop sending requests after the first 401. Repeated ones count as failed attempts and block the login.
- `/mcp` accepts `Accept` only without q-values and not as `*/*`. Check in the test with Claude what it sends, and whether it sends `Origin`.
- Publishing to GHCR has not run yet. Check image, labels and visibility with the first `v*` tag in milestone 4.
- More than 400 slow connections still lock others out until they close. Only a proxy or tunnel with a limit per address can prevent this. Milestone 4.
- Commits contain the user's real e-mail address. Settle this before the repository becomes public.
- `cloudflared` or another tunnel client is not installed on the development Mac. Needed in milestone 3.

## Post-v1 candidates

- Android widget: minimal Kotlin app in `clients/android-widget/`, reads `GET /api/v1/summary/today` with a read-only token and opens the PWA
- Meal templates stored on the server
