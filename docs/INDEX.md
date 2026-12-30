# Index of all documents

**required** = needed to lead the project. **on demand** = only for the named topic. **history** = finished, not updated any more.

## Living documents

| Path | Purpose | Label |
|---|---|---|
| `docs/OVERSEER.md` | the complete brief of the user, with roles, rules, review and communication | required |
| `docs/HANDOVER.md` | snapshot for the successor: state, pending user actions, failed approaches, commands | required |
| `docs/STATUS.md` | done, in progress, next, measurements, open problems | required |
| `CLAUDE.md` | conventions, commands and rules for every session | required |
| `docs/ARCHITECTURE.md` | components, data model, and the binding contracts | required |
| `docs/DECISIONS.md` | all decisions with reasons | required |
| `docs/INDEX.md` | this list | required |
| `README.md` | public start page: install, start, access, memory, development | on demand: what users see |
| `docs/guides/self-hosting.md` | permanent installation, public address, connecting Claude, backups, updates, other proxies | on demand: deployment and support for the user |
| `docs/guides/test-with-claude.md` | task 013, the test on the iPhone | history: passed on 2026-12-30. Still useful to record what a client sends. |
| `docs/design/aerocal/DESIGN.md` | the design from Google Stitch: colours, fonts, shapes. Next to it `components/`, `screens/` with HTML and pictures, `logo.svg`, `icon.svg` and `layers.jpg`. | on demand: work on the dashboard's look |
| `docs/guides/ios-widget.md` | installing the widget with Scriptable | on demand: the widget and support for the user |
| `docs/HOSTING.md` | comparison of hosting options, superseded | history |

## Tasks and reports

**Open:**

| Name | Label |
|---|---|
| `020-new-design` | **required** until it is merged. New design of the dashboard. No report yet. |
| `021-any-ai-app` | **required** until it is merged. OAuth and other changes, so that every AI app can connect. No report yet. |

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

`013` has no file here: it is the test in `docs/guides/test-with-claude.md`.
