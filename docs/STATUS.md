# Status

Last updated: 2026-12-30

## Now

Milestones 3 and 4 wait for one thing: the installation on the user's home device. Task 017 does not depend on it.

| Task | State |
|---|---|
| 001 to 012 | merged |
| 013 Test with Claude on the iPhone, see `guides/test-with-claude.md` | waits for the installation |
| 014 Dashboard with login and today screen (milestone 6) | merged |
| 015 Universal deployment and backups (milestone 4) | merged |
| 016 Edit entries and targets in the dashboard (milestone 6) | merged |
| 017 Changes without a clear answer, log limits, checks in CI | written, ready for a worker |

Whether a worker has started 017 shows in `git worktree list`.

## Next

- **Task 017:** the first three problems below.
- **After that, not written yet:** milestone 5, first the iOS widget and then the guides for Shortcuts, and next to it the rest of milestone 6: tokens, history, installation and offline use. The files do not overlap.
- **User:** installation with `guides/self-hosting.md`, then task 013.

## Milestones

| # | Content | State |
|---|---|---|
| 1 | Scaffold, Docker Compose, CI, database schema (tasks 001 to 003) | done 2026-12-30, tag `milestone-1` |
| 2 | Services and REST for products, meals and targets, with tests (tasks 004 to 007) | done 2026-12-30, tag `milestone-2` |
| 3 | Authentication, then MCP server, tested from the Claude iPhone app. Memory measurement. (tasks 008 to 013) | only 013 is open |
| 4 | Hosting decision, deployment, backups (task 015) | tools done, not installed yet |
| 5 | iOS Shortcuts, Android HTTP Shortcuts guide, Scriptable widget (parallel with 6) | open |
| 6 | PWA dashboard: today screen first, then edit and delete, a simple form for targets, tokens, history, installation and offline use (parallel with 5) | today screen, editing and targets done |
| 7 | Barcode lookup, weight and trends. Compare the weight trend with the logged intake and suggest adjusted targets, never change them automatically. | open |
| 8 | README with setup guides, release | open |

**Milestone 4 is done only when** the app survives a host reboot without manual steps, a nightly database backup is stored on a second device, a restore has been tested, and logging from Claude works over mobile data. Restart and restore worked on test hosts, but the milestone needs them on the real device.

**Milestone 6 includes** testing installation, login and the today screen in iOS Safari, Android Chrome, macOS Safari and Linux Chromium. Emulators are fine where no device is available. The README states what was not tested on real hardware.

## Measurements

- **Memory**, limits of 512 MB (app) and 256 MB (database), arm64: 215 and 83 MiB after start, at most 382 and 207 MiB under heavy load (task 012). The dashboard changes little (task 014).
- **Whole installation:** also the backup container with 2 to 20 MiB and Tailscale with 20 to 61 MiB, the latter only without a login (task 015).
- **Smallest limit of the app that survives load:** 320 MB.
- **Image:** 628 MB unpacked, 180 MB to download. JavaScript of each page of the dashboard: 147 KB, the same files for all.
- **A year of meals:** 756 KB per backup, 12 seconds for a restore.

## Needed from the user

See "Pending user actions" in `HANDOVER.md`.

## Open problems

**Bugs and weak points**

- **After a lost answer, the dashboard can claim something wrong.** The form for targets says "Nothing was changed" although the server has other values, a deleted upcoming target stays on the screen, and an entry that was opened again on old data does not send its first value. Found and reproduced in the review of 016. Part of task 017.
- **CI does not check `deploy/`.** Run `shellcheck` for `deploy/` and `scripts/`, and `deploy/tests/compare-compose.sh`. Part of task 017.
- **Logs of `app` and `db` have no size limit** in both Compose files. Part of task 017.
- ESLint 9 is not supported any more by its makers, as `npm ci` says. It stays until the plugins of the Next.js configuration support version 10. It is only used during development.
- Expired and revoked sessions are never removed from the table. Harmless for years.
- Products cannot be deleted, neither through REST nor MCP.
- Upcoming targets copy omitted values when they are saved, so a later change of today's targets does not reach them.
- Requests that are not valid HTTP get Tomcat's own page, and `/error` answers with JSON when it is opened directly.

**Limits that are accepted**

- Whoever can reach the public address can try passwords, 10 per address in 15 minutes. Guessing from many addresses is limited only by the length of the password.
- More than 400 slow connections lock others out until they close. Only a proxy with a limit per address prevents this.
- Own clients can block the login at home, for example a widget with a revoked token. Every client must stop after the first 401.
- A stolen token works until it is revoked, and nothing reports its use.
- `docker inspect` shows the owner password to whoever can use Docker.
- `suggest_targets` cannot know pregnancy, illness or eating disorders. It only says that the result does not apply then.

**To check later**

- With Claude (013): the dialog of the connector offers "API key" or "Request headers", what Claude sends as `Accept` and `Origin`, and whether it asks before `set_targets`.
- With the first `v*` tag: publishing to GHCR, labels, and visibility of the image. `latest` follows the newest tag, not the highest version.
- In milestone 5: tapping the widget probably opens Safari instead of the installed PWA, which would need a second login. The Shortcuts guide must say that amounts are sent as numbers, not as text.
- On real devices: password managers and Face ID, the on-screen keyboard (also over a dialog), the pickers for date and time, the back button of Android with an open dialog, screen readers, Firefox, and a server with amd64.

## Post-v1 candidates

- Android widget: minimal Kotlin app in `clients/android-widget/`, reads `GET /api/v1/summary/today` with a read-only token and opens the PWA
- Meal templates stored on the server
- Translations
