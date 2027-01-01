# Status

Last updated: 2026-12-31

## Now

Sammich works as a permanent installation with Claude, tested with a real account over the internet. The dashboard has its new design. Any AI app can connect with nothing but the address: the owner logs in and allows it on the page `/connect`. This was tested with invented apps, not with a real one. Repeated meals can be logged with a few taps on both phones, which was not tried on real ones. The dashboard shows earlier days, and their entries can be corrected there. The dashboard can be installed like an app and shows the last known day without a connection, which works in simulators of iOS and in Chromium on Linux, but was not tried on a real phone. AI apps can look up a barcode in Open Food Facts. **Version 1.0.0 is released since 2026-12-31,** with a public repository and image. All planned tasks of v1 are done, and the user has done the checks on the own devices. Next: several people per installation, and quick logging without setup.

| Task | State |
|---|---|
| 001 to 012 | merged |
| 013 Test with Claude on the iPhone, see `guides/test-with-claude.md` | done, no problem reported |
| 014 Dashboard with login and today screen (milestone 6) | merged |
| 015 Universal deployment and backups (milestone 4) | merged |
| 016 Edit entries and targets in the dashboard (milestone 6) | merged |
| 017 Changes without a clear answer, log limits, checks in CI | merged |
| 018 iOS widget (milestone 5) | merged |
| 019 Page for tokens in the dashboard (milestone 6) | merged |
| 020 New design of the dashboard (milestone 6) | merged |
| 021 Connect any AI app, server part | merged together with 022 |
| 022 Correct the limits for apps that register | merged |
| 023 Page `/connect`, and the kind `CLAUDE` became `ASSISTANT` | merged |
| 024 Quick logging with Shortcuts and HTTP Shortcuts (milestone 5) | merged. Building the shortcuts takes far too long, so 031 replaces them for most people |
| 025 History in the dashboard (milestone 6) | merged |
| 026 Install the dashboard and open it offline (milestone 6) | merged |
| 027 Test the dashboard on the four platforms (milestone 6) | merged. iOS and Linux tested, Android and Safari on the Mac not |
| 028 Look up a barcode in Open Food Facts (milestone 7) | merged |
| 029 Prepare version 1.0.0 (milestone 8) | merged |
| 030 Every diary belongs to a person | **open** |
| 031 Log repeated meals in the dashboard | **open** |
| 032 New look | **open**, starts after 031 |

## Next

One worker for the backend and one for the dashboard can always work at the same time. Numbers are given when a task is written.

| Backend | Dashboard |
|---|---|
| **[030](tasks/030-data-per-person.md)** data per person | **[031](tasks/031-log-in-dashboard.md)** quick logging, then release 1.1.0 |
| people, passwords, login with a name | **[032](tasks/032-new-look.md)** new look |
| water, weight, burned kcal: REST and MCP | people, menu of the person, greeting |
| meal types, more nutrients, figures of the week | water, weight, burned kcal, page "Progress" |
| products and barcodes through REST | filter for meal types, nutrition quality |
| data sent by the phone, with a ready-made shortcut | scan with the camera and create products, then a test of voice |

Each row ends with a release, if it is useful alone. `local/IDEAS.md` from the session that looks for improvements can change the order.

## Milestones

| # | Content | State |
|---|---|---|
| 1 | Scaffold, Docker Compose, CI, database schema (tasks 001 to 003) | done 2026-12-30, tag `milestone-1` |
| 2 | Services and REST for products, meals and targets, with tests (tasks 004 to 007) | done 2026-12-30, tag `milestone-2` |
| 3 | Authentication, then MCP server, tested from the Claude iPhone app. Memory measurement. (tasks 008 to 013) | done 2026-12-30, tag `milestone-3` |
| 4 | Hosting decision, deployment, backups (task 015) | done 2026-12-31, tag `milestone-4` |
| 5 | iOS Shortcuts, Android HTTP Shortcuts guide, Scriptable widget (parallel with 6) | done 2026-12-31, tag `milestone-5`. Android not tried. |
| 6 | PWA dashboard: today screen first, then edit and delete, a simple form for targets, tokens, history, installation and offline use (parallel with 5) | everything is built, and tested on the iPhone, the Mac and Linux. Open: Android Chrome |
| 7 | Barcode lookup with Open Food Facts. Weight and trends moved to after v1. | done 2026-12-31, tag `milestone-7` |
| 8 | README with setup guides, release | done 2026-12-31, tag `v1.0.0` |

**Milestone 4 is done only when** the app survives a host reboot without manual steps, a nightly database backup is stored on a second device, a restore has been tested, and logging from Claude works over mobile data. Restart and restore worked on test hosts, but the milestone needs them on a real installation.

**Milestone 6 includes** testing installation, login and the today screen in iOS Safari, Android Chrome, macOS Safari and Linux Chromium. Emulators are fine where no device is available. The README states what was not tested on real hardware.

## Measurements

- **Memory**, limits of 512 MB (app) and 256 MB (database), arm64: 215 and 83 MiB after start, at most 382 and 207 MiB under heavy load (task 012). The dashboard changes little (task 014).
- **Whole installation:** also the backup container with 2 to 20 MiB and Tailscale with 20 to 61 MiB, the latter only without a login (task 015).
- **Smallest limit of the app that survives load:** 320 MB.
- **Image:** 628 MB unpacked, 180 MB to download. JavaScript of each page of the dashboard: 156 KB, the same files for all. For offline use, a device stores 31 files with 963 KB. Fonts: 74 KB on most pages, 110 KB on the today screen. Picture of the login: 17 KB.
- **A year of meals:** 756 KB per backup, 12 seconds for a restore.

## Needed from the user

See "Pending user actions" in `HANDOVER.md`.

## Open problems

**Bugs and weak points**

- **A very slow server can store a change after the dashboard has already loaded the old values.** They then look current until the next refresh. Accepted for now: it needs an answer that takes longer than 15 seconds.
- **Fields of the targets form that were not edited keep their first values,** also if another client changes them in the meantime. Saving replaces all four. Rare with one user.
- **Two tabs and a logout:** if one tab logs out in the moment in which another gets the day, that tab stores it again. Its next request gets a 401 and removes it.
- **Offline after a logout,** a page that the browser kept in memory can show its old values once more, marked as old.
- **After turning an iPhone back to portrait,** the installed app stays scrolled by about 60 px until the page is scrolled. iOS does this.
- **The keyboard of the iPhone first covers a part of the login** in the installed app: the password field on iOS 26 until the first letter, the button on iOS 18 until the page is scrolled. The return key works. Possible correction: scroll to the form when `visualViewport` gets smaller.
- **Chromium writes its storage with a delay.** If it is killed within seconds after a logout, the old day can be there again offline. A page cannot prevent it.
- **Barcodes:** made-up numbers often have an entry in Open Food Facts, and some entries are wrong. Only the comparison with the package helps. If the set of values per 100 ml has only kJ, the kcal are converted and can differ by 1 from the package, although another set has the printed kcal.
- **`sammich.dashboard.location` with `..` in its path** stops the start. Only for development, see `CONTRIBUTING.md`.
- ESLint 9 is not supported any more by its makers, as `npm ci` says. It stays until the plugins of the Next.js configuration support version 10. It is only used during development.
- Expired and revoked sessions are never removed from the table. Harmless for years.
- Products cannot be deleted, neither through REST nor MCP.
- A search for one short word with a typo finds nothing: "skir" and "Skyr" have a similarity of 0.40, and the limit is 0.45. With a second word or the right spelling it works.
- Upcoming targets copy omitted values when they are saved, so a later change of today's targets does not reach them.
- Requests that are not valid HTTP get Tomcat's own page, and `/error` answers with JSON when it is opened directly.

**Limits that are accepted**

- **AI apps with OAuth:** links to `/oauth/authorize` with an error can lead to an address that a stranger has registered (open redirect). The standard demands it, and it gives no access. Dynamic registration is deprecated in MCP 2026-07-28 and stays at least 12 months, so metadata documents will be needed one day. A stranger can still block new connections by keeping 100 apps with open requests, which has to be repeated every 10 minutes from 10 addresses. With 100 registrations within the seconds between the registration of an app and its request, a stranger can also push that app out, and it has to be added again. Connected apps are not affected. Apps that run in a browser cannot read the answers, because there is no CORS.
- Whoever can reach the public address can try passwords, 10 per address in 15 minutes. Guessing from many addresses is limited only by the length of the password.
- More than 400 slow connections lock others out until they close. Only a proxy with a limit per address prevents this.
- Own clients can block the login at home, for example a widget with a revoked token. Every client must stop after the first 401.
- A stolen token works until it is revoked, and nothing reports its use.
- `docker inspect` shows the owner password to whoever can use Docker.
- `suggest_targets` cannot know pregnancy, illness or eating disorders. It only says that the result does not apply then.

**To check later**

- **`lookup_barcode` with a real AI app,** above all whether it reads the digits from a photo, and shows the values before it saves them. The makers of Open Food Facts say that version 3 of the API still changes: if every lookup is `UNAVAILABLE`, look at the change log first.
- **Cloudflare and other proxies that change pages** prevent storing the files for offline use, because their hashes do not match then. Not tested. Everything else works.
- **One end-to-end test failed once** in 023, "stopped server, on the login and on the today screen" in WebKit, while four stacks ran. It passed 16 times in a row afterwards. If it fails in CI, look at its limit of 5 seconds after the restart.
- **The unstable test "never covers a control with the focus …"** in WebKit on Linux is explained and corrected (025): WebKit scrolls a moment after the focus, and a font that arrived late could push the control below the navigation. If it fails again, the cause is a new one.
- **Errors of `/oauth/authorize` are JSON in the browser,** for example when an app was forgotten. A readable page would be nicer. Decide after the test with a real app.
- **AI apps other than Claude:** ChatGPT, Gemini and Mistral with a real account. Custom apps in Gemini are limited to the USA and English for now, and the help page of ChatGPT names only business plans. A user reported that Gemini never exchanged the code, although the server had accepted everything.
- **Android, never seen:** the back button with an open dialog, the navigation while the address bar shrinks, the maskable icon, and the installation. An emulator needs the licence `android-sdk-arm-dbt-license`, see [report 027](reports/027-four-platforms.md).
- **The new design on real devices:** the button that shows the password together with password managers, and high contrast on Windows.
- **Reloading the page while a token is being created** can leave one that nobody has seen. The list shows it as never used.
- **The tag `latest` of the image** follows the newest tag, not the highest version. It matters only if an old version gets a correction.
- Tapping the widget probably opens Safari instead of the installed PWA, which would need a second login.
- **Quick logging on Android:** the scripts ran only against an imitation of the app.
- On real devices: password managers and Face ID, screen readers, the iPad, Firefox, and a server with amd64.

## After v1

**Planned: activity data together with `log_weight`.** Requested by the user on 2026-12-30.

- The phone pushes steps and active kcal through a REST endpoint. On the iPhone, an iOS Shortcut does it, on Android an existing app for Health Connect. No native app.
- **Its token can only write.** It needs a kind of its own, because `SHORTCUT` can also read.
- **A repeated sync replaces the totals of the day** and never adds up, so the endpoint takes a day and its totals, not single activities.
- **Activity is context only.** It never changes targets or remaining calories, and `suggest_targets` keeps using the activity level that the user describes.
- `log_weight` is an MCP tool. With it, the weight trend is compared with the logged intake, and an adjusted target can be suggested. Targets never change automatically.
- To settle before the task: the contract of the endpoint, which day a sync after midnight belongs to in the configured timezone, which apps for Health Connect can send REST requests, and where the dashboard and the summary show activity.

**Candidates**

- Android widget: minimal Kotlin app in `clients/android-widget/`, reads `GET /api/v1/summary/today` with a read-only token and opens the PWA
- Meal templates stored on the server
- Translations
