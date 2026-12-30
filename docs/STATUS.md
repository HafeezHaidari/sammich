# Status

Last updated: 2026-12-30

## Now

Sammich runs on the user's home device and works with Claude. Tasks 020 and 021 can be worked on at the same time.

| Task | State |
|---|---|
| 001 to 012 | merged |
| 013 Test with Claude on the iPhone, see `guides/test-with-claude.md` | done, no problem reported |
| 014 Dashboard with login and today screen (milestone 6) | merged |
| 015 Universal deployment and backups (milestone 4) | merged |
| 016 Edit entries and targets in the dashboard (milestone 6) | merged |
| 017 Changes without a clear answer, log limits, checks in CI | merged |
| 018 iOS widget (milestone 5) | merged, not tested on an iPhone |
| 019 Page for tokens in the dashboard (milestone 6) | merged |
| 020 New design of the dashboard (milestone 6) | written, ready for a worker |
| 021 Connect any AI app, server part | written, ready for a worker |

Whether a worker has started one shows in `git worktree list`.

## Next

- **Tasks 020 and 021**, at the same time. Their files do not overlap.
- **After both, not written yet:** the page `/connect` for agreeing to a new AI app, and the kind `CLAUDE` becomes `ASSISTANT` in the database, API, scripts, dashboard and guides.
- **After that, not written yet:** guides for Shortcuts on iOS and HTTP Shortcuts on Android (rest of milestone 5), then history, installation and offline use of the dashboard (rest of milestone 6).
- **User:** test the widget on the iPhone, update the installation, copy of the backups on a second device, restart of the device. See `HANDOVER.md`.

## Milestones

| # | Content | State |
|---|---|---|
| 1 | Scaffold, Docker Compose, CI, database schema (tasks 001 to 003) | done 2026-12-30, tag `milestone-1` |
| 2 | Services and REST for products, meals and targets, with tests (tasks 004 to 007) | done 2026-12-30, tag `milestone-2` |
| 3 | Authentication, then MCP server, tested from the Claude iPhone app. Memory measurement. (tasks 008 to 013) | done 2026-12-30, tag `milestone-3` |
| 4 | Hosting decision, deployment, backups (task 015) | installed. Open: restart, backup on a second device, restore on the real device |
| 5 | iOS Shortcuts, Android HTTP Shortcuts guide, Scriptable widget (parallel with 6) | widget done, guides open |
| 6 | PWA dashboard: today screen first, then edit and delete, a simple form for targets, tokens, history, installation and offline use (parallel with 5) | today screen, editing, targets and tokens done |
| 7 | Barcode lookup, weight and trends. Compare the weight trend with the logged intake and suggest adjusted targets, never change them automatically. | open |
| 8 | README with setup guides, release | open |

**Milestone 4 is done only when** the app survives a host reboot without manual steps, a nightly database backup is stored on a second device, a restore has been tested, and logging from Claude works over mobile data. Restart and restore worked on test hosts, but the milestone needs them on the real device.

**Milestone 6 includes** testing installation, login and the today screen in iOS Safari, Android Chrome, macOS Safari and Linux Chromium. Emulators are fine where no device is available. The README states what was not tested on real hardware.

## Measurements

- **Memory**, limits of 512 MB (app) and 256 MB (database), arm64: 215 and 83 MiB after start, at most 382 and 207 MiB under heavy load (task 012). The dashboard changes little (task 014).
- **Whole installation:** also the backup container with 2 to 20 MiB and Tailscale with 20 to 61 MiB, the latter only without a login (task 015).
- **Smallest limit of the app that survives load:** 320 MB.
- **Image:** 628 MB unpacked, 180 MB to download. JavaScript of each page of the dashboard: 149 KB, the same files for all.
- **A year of meals:** 756 KB per backup, 12 seconds for a restore.

## Needed from the user

See "Pending user actions" in `HANDOVER.md`.

## Open problems

**Bugs and weak points**

- **A very slow server can store a change after the dashboard has already loaded the old values.** They then look current until the next refresh. Accepted for now: it needs an answer that takes longer than 15 seconds.
- **Fields of the targets form that were not edited keep their first values,** also if another client changes them in the meantime. Saving replaces all four. Rare with one user.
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

- **AI apps other than Claude:** ChatGPT, Gemini and Mistral with a real account, after the page `/connect` exists. Custom apps in Gemini are limited to the US and English for now.
- **The widget on an iPhone,** with the checklist in [report 018](reports/018-ios-widget.md): layout, reading the Keychain while locked, and whether iOS keeps the `Authorization` header.
- **Reloading the page while a token is being created** can leave one that nobody has seen. The list shows it as never used.
- With the first `v*` tag: publishing to GHCR, labels, and visibility of the image. `latest` follows the newest tag, not the highest version.
- In milestone 5: tapping the widget probably opens Safari instead of the installed PWA, which would need a second login. The Shortcuts guide must say that amounts are sent as numbers, not as text.
- On real devices: password managers and Face ID, the on-screen keyboard (also over a dialog), the pickers for date and time, the back button of Android with an open dialog, screen readers, Firefox, and a server with amd64.

## Post-v1 candidates

- Android widget: minimal Kotlin app in `clients/android-widget/`, reads `GET /api/v1/summary/today` with a read-only token and opens the PWA
- Meal templates stored on the server
- Water and meal types, which the design in `design/aerocal/` shows. Both need the backend and MCP tools first.
- Translations
