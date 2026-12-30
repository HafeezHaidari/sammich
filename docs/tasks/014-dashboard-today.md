# Task 014: Dashboard with login and today screen

You are a worker on Sammich, a self-hosted nutrition tracker. The backend is complete for this task. This is the first part of the dashboard.

## 1. Goal and context

The owner opens Sammich in a browser, logs in, and sees at a glance what was eaten today and what is left. Phones come first. Editing, targets, history, installation as an app and offline use follow in later tasks.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard", "Shared JSON" (day), "REST API", "Authentication", "Protection against abuse", "Errors"
3. `docs/DECISIONS.md`: "Dashboard" and "Stack"
4. `backend/Dockerfile`, `compose.yaml`, `.github/workflows/ci.yml`, `backend/src/main/java/sammich/auth/`

## 2. Scope

You may create or change only:

- `dashboard/**`
- `backend/Dockerfile` or a `Dockerfile` in the root, `.dockerignore` files, `compose.yaml`, `compose.claude-test.yaml`, only so that the image contains the dashboard
- `backend/src/main/**` and `backend/src/test/**`, only for serving static files and their headers
- `.github/workflows/ci.yml`, for a job that checks the dashboard and for the new build
- `CLAUDE.md`, only the tables "Layout" and "Commands"
- `README.md`, sections "Start" and "Development"
- `docs/reports/014-dashboard-today.md`

Build the following.

**Project**
- Next.js 16.5 with the App Router and `output: "export"`, React 19, strict TypeScript, CSS Modules, npm with a lock file. Runtime dependencies: only `next`, `react` and `react-dom`. For development: TypeScript, ESLint with the configuration of Next.js, Vitest, Testing Library and Playwright.
- No request to any other server: no external fonts, images, scripts or telemetry, neither in the browser nor in the build besides npm.

**Serving**
- The image is built with a Node stage on the native platform, and Spring Boot serves the files. Building for both platforms still needs no emulation.
- Files with a hash in their name are cached for a year, HTML never without asking the server.
- Headers as described under "Dashboard". Scripts work without `unsafe-inline`.
- Unknown paths outside of `/api/` and `/mcp` show the dashboard's own 404 page with status 404.

**Login**
- Password field that password managers recognise. Clear messages for a wrong password, a blocked address with the remaining time, and an unreachable server.
- Logout from the today screen.

**Today screen**
- As described under "Dashboard".

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. The dashboard displays values of the API and calculates none.
- `CLAUDE.md`, all rules. Nothing about meals or credentials in the browser's storage, console or URL.

## 4. Non-goals

- No editing, deleting, logging, targets form, tokens, history or settings
- No manifest, service worker, icons for installation or offline data
- No UI library, state library, chart library or Tailwind
- No translations. Texts are English, numbers and times follow the browser's language.
- No new REST endpoints

## 5. Acceptance criteria

1. `npm ci`, lint, type check, unit tests and build pass in `dashboard/`. `./mvnw verify` passes, and existing tests are unchanged.
2. The Compose stack serves the dashboard at `/` with one command, healthy within the memory limits. The report has image size and memory before and after.
3. Playwright tests run against the real stack, not against mocks, in Chromium and WebKit, at 375 × 667, 412 × 915 and 1280 × 800.
4. They cover: login, wrong password, blocked address, logout, a day without entries and targets, a full day with estimates, values over the target, and only some targets set.
5. They cover an ended session: exactly one request gets 401, then the login appears and no further request follows. After login, the today screen is back.
6. They cover an unreachable server and an error 500: a clear message, a way to try again, and data that is already shown stays with its time and is marked as old.
7. The today screen updates when the tab becomes visible again, at most once every 30 seconds.
8. A test checks that all displayed numbers equal the API response, formatted for German and for US English.
9. Axe finds no violation on any screen, in light and in dark mode. Everything works with the keyboard and with text enlarged to 200%.
10. A test loads every page and fails if the browser reports a violation of the Content Security Policy, an error in the console, or a request to another origin.
11. Tests of the backend cover the headers, the caching, the 404 page, and that `/api/` and `/mcp` still answer as before.
12. The transferred JavaScript of the today screen is below 200 KB compressed, and the report names it.
13. Screenshots of all states in both modes at 375 × 667 are in `docs/reports/014/`, with invented data.
14. CI runs all checks. `actionlint` reports nothing.

## 6. Branch and commands

The user tests with Claude at the same time from the main checkout. Work in your own worktree and never change files or the branch there:

```bash
git worktree add .claude/worktrees/014-dashboard -b task/014-dashboard-today main
```

Do not touch containers or volumes of the project `sammich-claude-test` and leave port 18080 alone. Commit all your work on your branch, including the report. Do not merge or push.

Generate the passwords for your local `.env` in the worktree yourself and never print them or a token. Afterwards remove your stack, its volume and `.env`. Keep the worktree.

## 7. Report

Write `docs/reports/014-dashboard-today.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** folders and important files with one line each
2. **Patterns:** in at most ten lines, how later screens fetch data, handle errors, are styled and tested
3. **Dependencies:** each with its version and reason
4. **Test output:** the final lines of all checks
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Not tested on real devices:** what emulation cannot show
7. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `014 done` or `014 blocked: <reason>`.
