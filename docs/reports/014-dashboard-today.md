# Report 014: Dashboard with login and today screen

All 14 acceptance criteria pass locally. The changed CI workflow has not run on GitHub, because nothing was pushed.

## Changes

**Dashboard** (`dashboard/`)

| File | Content |
|---|---|
| `src/lib/api.ts` | the only module that sends requests: types, errors, login, logout, loading the day |
| `src/lib/useToday.ts` | when the day is loaded, kept, marked as old or dropped |
| `src/lib/format.ts` | numbers, dates and times in the browser's language |
| `src/components/` | `Dashboard` (login or today), `Login`, `Today`, `Nutrients`, `Entries`, `ErrorMessage` |
| `src/app/` | the page, the 404 page, colours by role in `globals.css`, a small icon for the tab |
| `e2e/` | tests against the real stack. `setup.ts` starts and removes the stack, `proxy.ts` adds HTTPS, `states.ts` lists every state |

**Serving**

| File | Content |
|---|---|
| `backend/src/main/java/sammich/dashboard/` | lists the files at startup, calculates the hashes for the policy, sets headers and caching, shows the 404 page |
| `backend/src/main/resources/application.yaml` | compression, only for the types of the dashboard's files |
| `Dockerfile`, `.dockerignore` | moved from `backend/` to the root, with a Node stage |
| `compose.yaml`, `.github/workflows/ci.yml` | new build context, jobs `dashboard` and `e2e`, a check that `/` is served |
| `CLAUDE.md`, `README.md` | layout, commands, start and development |

## Patterns

1. Add requests to `src/lib/api.ts`. Every failure is an `ApiError` with a `kind`.
2. Run dependent requests one after the other, so that an ended session causes a single 401.
3. A 401 goes to `onUnauthorized` of `Dashboard`, which shows the login. The screen is removed and with it its timers.
4. `ErrorMessage` turns an `ApiError` into text. Place it in an element with `role="alert"`, next to a button to try again.
5. Never calculate. Show values with `src/lib/format.ts`, and times in the day's `timezone`.
6. Style with CSS Modules, the colours of `globals.css`, and sizes in `rem`. Inline styles and scripts are blocked.
7. Test logic with Vitest, and screens in `e2e/`. Add each new state to `e2e/states.ts`: accessibility and screenshots then cover it.
8. A new page `src/app/example/page.tsx` is served at `/example` without changes in the backend.

## Dependencies

| Package | Version | Reason |
|---|---|---|
| `next` | 16.5.3 | framework, static export |
| `react`, `react-dom` | 19.3.1 | needed by Next.js |
| `typescript` | 6.0.3 | types. Version 7 is not supported by the ESLint configuration of Next.js. |
| `@types/node`, `@types/react`, `@types/react-dom` | 24.19.5, 19.3.4, 19.3.0 | types for TypeScript |
| `eslint`, `eslint-config-next` | 9.39.5, 16.5.3 | lint. Three plugins of the configuration do not support ESLint 10. |
| `vitest`, `jsdom` | 5.1.2, 31.3.0 | unit tests, and the DOM they run in |
| `@testing-library/react`, `@testing-library/dom` | 16.3.3, 10.4.2 | tests of components. The second is required by the first. |
| `@playwright/test`, `@axe-core/playwright` | 1.66.1, 4.14.1 | end-to-end tests, and Axe for criterion 9 |

The first two rows are the only runtime dependencies.

## Test output

`npm run lint` and `npm run typecheck` print nothing. The others:

```text
npm test                                   Tests  39 passed (39)
npm run build                              ✓ Generating static pages using 5 workers (4/4)
npm run e2e -- --project='chromium-*'      108 passed (2.0m)
npm run e2e -- --project='webkit-*'        108 passed (2.6m)
./mvnw -B verify                           Tests run: 1086, Failures: 0, Errors: 0, Skipped: 0
                                           BUILD SUCCESS
actionlint 1.7.12                          no output, exit code 0
```

`npm ci`, lint, types, unit tests, build and `./mvnw verify` ran in a fresh clone. After the full end-to-end run, only the removal of the test's image changed. The login tests ran again afterwards, and no container, volume or image of the tests was left.

## Measurements

| | Before (`main`) | After |
|---|---|---|
| Image, unpacked | 628 MB | 628 MB |
| Image, content | 179.3 MB | 179.5 MB |
| App after start | 212 MiB | 212 MiB |
| App, highest under load | 248 MiB | 262 MiB |
| Database after start | 82 MiB | 83 MiB |
| Database, highest under load | 117 MiB | 116 MiB |
| Time until healthy | 8 s | 8 s |

Limits of 512 and 256 MB, arm64, one run each. Load is `scripts/load-test.py load logins`. After the change, the page was also requested 1500 times and each script 100 times at the same time. Nothing was killed.

**JavaScript of the today screen:** 141,355 bytes compressed in 6 files. Almost all of it is Next.js and React.

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | see "Test output". No existing test was changed, 30 were added in the backend. |
| 2 | pass | `docker compose up --build -d --wait`, then `/` answers 200. See "Measurements". |
| 3 | pass | `playwright.config.ts`: two browsers with three sizes each |
| 4 | pass | `login.spec.ts`, `today.spec.ts` |
| 5 | pass | "ended session causes one failed request, then the login". It also returns to the tab twice and moves the clock by a day. |
| 6 | pass | no connection, a stopped container, and a real error 500 caused by a renamed table |
| 7 | pass | "returning to the tab updates at most every 30 seconds", and unit tests to the millisecond |
| 8 | pass | "all numbers equal the answer of the API" compares every number on the screen, in order, for `de-DE` and `en-US` |
| 9 | pass | 15 states with Axe in both modes, at 200% without cut text or scrolling sideways, targets of at least 44 px, and one test only with the keyboard |
| 10 | pass, see deviation 1 | "no violation of the policy …". It also injects a script to prove that a violation is noticed. |
| 11 | pass | `DashboardTests`, `DashboardApiPathTests` |
| 12 | pass | 141 KB. A test fails above 200 KB. |
| 13 | pass | 30 pictures in `docs/reports/014/`, renewed with `npm run screenshots` |
| 14 | pass, only locally | `actionlint` reports nothing. The commands were run on macOS, not on the runners. |

A build for `linux/amd64` and `linux/arm64` succeeded, and all `RUN` steps ran on the native platform.

## Not tested on real devices

Everything ran in Playwright's browsers on macOS. This does not show:

- password managers and Face ID in iOS Safari and Android Chrome
- the on-screen keyboard, the notch, and the text size of iOS
- what iOS does with a tab in the background. The tests only simulate leaving and returning to the tab.
- screen readers. Axe checks the markup, not how it sounds.
- Firefox and slow mobile networks

## Deviations

1. **The console test accepts two messages.** Browsers report every answer with an error status, and scripts cannot prevent it. The test demands exactly one 401 for `/summary/today` when nobody is logged in, and accepts the 404 of the unknown address. Everything else fails.
2. **The tests use HTTPS through a small proxy** in front of the stack. WebKit does not store the `Secure` cookie on `http://localhost`. The proxy passes everything on unchanged and gives each test its own client address.
3. **Without HTTPS, Safari cannot log in.** The login then says that the browser did not keep it. The README mentions it.
4. **Each refresh sends two requests**, because only the server knows which day it is in its timezone.
5. **After midnight the day is replaced at once**, also within the 30 seconds. Otherwise yesterday's data could be shown as today.
6. **A "Refresh" button** was added, because an open tab does not update by itself.
7. **Times use the server's timezone.** If the device has another one, the screen says so.
8. **Dates have only digits**, so that German month names do not appear in English text.
9. **`/error` still answers with JSON** when it is opened directly. It belongs to the existing error handling.
10. **Without the files of the dashboard, the backend answers as before.** This keeps the existing tests unchanged. `sammich.dashboard.location` can point to a local build.
11. **API answers are not compressed**, because they can contain a token.
12. **ESLint 9 and TypeScript 6** instead of the newest versions, see "Dependencies".

## Open problems

- **CI has not run.** WebKit on Linux handles the Tab key differently from macOS, so the keyboard test is the most likely to need a change.
- **An ended session is one failed attempt for every time the page is opened**, because the browser keeps the cookie until the next login. Ten times within 15 minutes would block the login. The server could remove an invalid cookie with its 401, but that changes the contract.
- **Entries cannot be opened, changed or deleted yet**, as planned for later tasks.
- `docs/STATUS.md` needs an update, which the task does not allow.
- During the work, the stack `sammich-claude-test` and `.env.claude-test` disappeared. No command of this task named them. It matches `scripts/claude-test.sh stop` with a confirmed deletion.
