# Index of all documents

**required** = needed to lead the project. **on demand** = only for the named topic. **history** = finished, not updated any more.

## Living documents

| Path | Purpose | Label |
|---|---|---|
| `docs/OVERSEER.md` | the complete brief of the user, with roles, rules, review and communication | required |
| `docs/HANDOVER.md` | snapshot for the successor: state, open branch, pending user actions, failed approaches, commands | required |
| `local/INSTANCE.md` | the user's installation: device, address, state, where its secrets are. Only on the user's computer, ignored by Git. | required, if it exists |
| `docs/STATUS.md` | done, in progress, next, measurements, open problems | required |
| `CLAUDE.md` | conventions, commands and rules for every session | required |
| `docs/ARCHITECTURE.md` | components, data model, and the binding contracts | required |
| `docs/DECISIONS.md` | all decisions with reasons | required |
| `docs/INDEX.md` | this list | required |
| `README.md` | public start page: install, start, access, memory, development | on demand: what users see |
| `CONTRIBUTING.md` | starting from the source, tests and rules for contributors | on demand: what contributors see |
| `CHANGELOG.md` | what each version has, with known limits | on demand: every release |
| `SECURITY.md` | how to report a security problem | on demand: security reports |
| `docs/guides/self-hosting.md` | permanent installation, public address, connecting Claude, backups, updates, other proxies | on demand: deployment and support for the user |
| `docs/guides/test-with-claude.md` | task 013, the test on the iPhone | history: passed on 2026-12-30. On demand to record what an AI app sends. |
| `docs/design/aerocal/DESIGN.md` | the second design from Google Stitch, of 2027-01-01: colours, fonts, shapes. Next to it `components/`, `screens/` with HTML and pictures, `logo.svg`, `icon.svg` and `layers.jpg`. | on demand: work on the dashboard's look |
| `docs/guides/ios-widget.md` | installing the widget with Scriptable | on demand: the widget and support for the user |
| `docs/guides/quick-logging.md` | logging repeated meals with Shortcuts on the iPhone and HTTP Shortcuts on Android. Tests read its texts. | on demand: quick logging and support for the user |
| `docs/guides/install-dashboard.md` | installing the dashboard on phones and computers, and what works without a connection | on demand: installation, offline use and support for the user |
| `docs/HOSTING.md` | comparison of hosting options | history: superseded by "Hosting" in `DECISIONS.md` and the guide for self-hosting |
| `docs/guides/connect-ai-apps.md` | connecting ChatGPT, Gemini, Mistral, Claude and others | on demand: AI apps and support for the user |

## Tasks and reports

**Open:**

| Name | Label |
|---|---|
| `030-data-per-person` | **required** until it is merged. Every meal, target and token belongs to a person. No report yet. |
| `031-log-in-dashboard` | **required** until it is merged. Quick logging in the dashboard. No report yet. |
| `032-new-look` | **required** until it is merged. The second design. Starts after 031. No report yet. |

**Finished:** each task `docs/tasks/<name>.md` has its report `docs/reports/<name>.md`. All are **history**: they show what was asked and checked at that time, and are not corrected later. What still matters from them is in the living documents.

| Name | Result |
|---|---|
| `001-backend-scaffold` | Spring Boot application, Compose stack, start stops without a database password |
| `002-database-schema` | schema `V1`, constraints, search index |
| `003-ci` | CI with tests, stack and images for two platforms. Publishes only for `v*` tags. |
| `004-products` | products, search, error format, no sensitive data in logs |
| `005-targets-and-days` | timezone, targets with start dates, days |
| `006-log-meals` | logging with idempotency, estimates, possible duplicates |
| `007-edit-entries` | edit and delete entries, rounding of servings corrected |
| `008-authentication` | tokens, sessions, permissions per kind, `create-token.sh` |
| `009-hardening` | limit for failed attempts, trusted proxies, 64 KB limit, `Origin` |
| `010-mcp-server` | MCP server with seven tools and exact numbers |
| `011-targets` | `get_targets`, `suggest_targets`, start dates, limits with sources. Nine tools in total. |
| `012-memory-and-test-setup` | runs in 512 MB under load. Its test setup with Cloudflare was removed later. |
| `014-dashboard-today` | login and today screen, end-to-end tests. Screenshots in `docs/reports/014/`. |
| `015-deployment` | `deploy/` with Tailscale Funnel, backups, restore and updates. Contains the short list of steps for the user. |
| `016-dashboard-edit-and-targets` | edit and delete entries, page for targets, cookie of an ended session is removed. Patterns for forms and dialogs. |
| `017-unclear-answers-and-checks` | the rule what a form sends when the data may be old, log limits, `scripts` job and split end-to-end tests in CI |
| `018-ios-widget` | widget for the iPhone. Its report has the checklist for the real device. |
| `019-dashboard-tokens` | page that creates, lists and revokes tokens |
| `020-new-design` | the design of the dashboard in both modes, with all differences from the pictures and their reasons. Comparisons in `docs/reports/020/`. |
| `021-any-ai-app` | the server part of OAuth, neutral input schemas, `Accept` and `Origin` for every AI app. Its report describes the API for the page `/connect`, the threats, and what each provider needs. |
| `022-oauth-app-limits` | 10 redirect addresses, and the oldest waiting app makes room. Its report explains the order of the locks. |
| `023-connect-page` | the page on which the owner allows an AI app, and the kind `ASSISTANT` instead of `CLAUDE`. Its report has all texts of the page. |
| `024-quick-logging` | guide and scripts for logging repeated meals on both phones. Its report has the checklists for real phones. |
| `025-history` | earlier days in the dashboard, with the same editing as today. Its report has the measurement of when WebKit scrolls to the focus, and how to run the tests in the Ubuntu of CI. |
| `026-install-and-offline` | the dashboard as an app, with the last day offline, and current values after going back. Its report has what is stored where, and a checklist for real devices. |
| `027-four-platforms` | the dashboard in Safari on iOS and Chromium on Linux, with two corrections for the iPhone. Its report has the checklists for a real iPhone and Safari on the Mac, and why Android was not possible. |
| `028-barcode-lookup` | the tool `lookup_barcode` with Open Food Facts, with limits against slow and hostile answers |
| `029-prepare-release` | README, `CONTRIBUTING.md`, `CHANGELOG.md`, `SECURITY.md`, version 1.0.0, and the check of the tag in CI |

`013` has no file here: it is the test in `docs/guides/test-with-claude.md`.
