# Task 026: Install the dashboard and open it offline

You are a worker on Sammich, a self-hosted nutrition tracker. This task makes the dashboard an app that can be installed on a phone or computer and opens without a connection.

## 1. Goal and context

The dashboard is a website. On a phone it needs a browser, and without a connection it shows the browser's error page. It should be on the home screen with its own icon, open at once, and show the last known day when Sammich cannot be reached, never as if it were current.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard", above all "Installation and offline use" (the contract of this task), "States", "Page for agreeing", "Tokens page", "Headers", "Serving" and "Rules for its code"; "Sessions"
3. `docs/reports/014-dashboard-today.md` for the test setup, `docs/reports/025-history.md` for `useLoad` and going back
4. `dashboard/src/lib/useLoad.ts`, `useToday.ts`, `useHistory.ts`, `api.ts`, `dashboard/src/components/Dashboard.tsx`, `Today.tsx`, `NewTokenDialog.tsx`, `ConnectPage.tsx`, `dashboard/e2e/`, `backend/src/main/java/sammich/dashboard/`, `Dockerfile`, `.dockerignore`

## 2. Scope

You may create or change only:

- `dashboard/**`
- `.dockerignore` and `Dockerfile`: only so that the image gets the new files
- `backend/src/test/java/sammich/dashboard/**`: only new tests for the headers of the new files
- `docs/guides/install-dashboard.md` (new), and one line in `README.md` that links to it
- `docs/reports/026-install-and-offline.md`, and pictures in `docs/reports/026/` if they help

**Commit the three parts separately, in this order.**

**Part 1: going back shows current values.** Browsers can keep a page in memory and show it unchanged when the user goes back. The history loads its data again then, but the other pages do not. The overseer confirmed it in Chromium: after a change on another page, going back to the today screen sent no request and kept the old values. Move the solution of `useHistory.ts` into `useLoad`, so that every page has it. A decision on `/connect` must still never be offered again, and a token that was shown must not come back.

**Part 2: installation.** Manifest, icons and theme colours, and the guide.

**Part 3: offline use.** Service worker and the stored day.

## 3. Contracts

- `docs/ARCHITECTURE.md`, "Installation and offline use". No endpoint changes.
- `CLAUDE.md`, all rules. The Content Security Policy is not loosened.

## 4. Non-goals

- No change of the backend's code. If one seems necessary, document it as a blocker for that point and finish the rest.
- No new dependency, also not for the service worker or the icons
- No changes while offline: nothing is queued, stored for later or sent again
- No push messages, background sync, own "Install" button, share target, shortcuts in the manifest, or badge
- No offline data for history, targets or tokens
- No test on real devices or in simulators. That is the next task.

## 5. Acceptance criteria

1. `npm ci`, lint, type check, unit tests, build and all end-to-end tests pass in Chromium and WebKit at all three sizes. `./mvnw verify` passes.
2. **Going back:** with Chromium's real page cache, the today screen, history, targets and tokens show the new values after a change on another page. After a logout, going back shows no values for longer than the answer of the server takes, and then the login. `/connect` and the dialog with a new token behave as before.
3. **Installable:** Chromium reports no error for the installation (`Page.getInstallabilityErrors` over CDP) at the address of the stack. The manifest has all fields of the contract. The icons are right: sizes, no transparency in the one for Apple, and everything important of the maskable one inside of the safe zone. Look at each picture yourself.
4. **Opening offline:** after one visit with a login, every page of the navigation opens without a connection, also at an address with parameters, and also if the server only answers with 502. The today screen shows the stored day, marked as old and with its time. The others say that Sammich cannot be reached.
5. **Never as today:** a stored day whose date is over in the server's timezone is not shown and is removed, also with a device in another timezone. Tests cover both sides of midnight.
6. **Coming back online:** the page loads by itself, and the mark for old data disappears.
7. **What is stored:** exactly the static files, and one day in the storage of the contract. No answer of `/api/`, `/oauth/` or `/mcp`, no password, no token and no address of `/connect` is in the caches or in any storage. The test lists everything that is there.
8. **Removed:** the stored day is gone after the logout, after a 401 on any page, and after a revoked session, in both cases before the login is shown.
9. **`/connect`** is never answered by the service worker, and does not register it.
10. **Updates:** when the server gets a new version, the next visit with a connection shows the new version at once, without a second reload. The files of the old version are removed. No mix of files from two versions is ever shown, also when the connection breaks while the new files are being stored. Test it with two builds.
11. **Policy:** pages from the cache have the same `Content-Security-Policy` as those from the server. No violation, error in the console or request to another origin.
12. A broken, incomplete or foreign value in the storage, a full storage and a browser without service workers or without storage change nothing: the dashboard works as before.
13. Every new state is in `e2e/states.ts`. JavaScript of each page stays below 200 KB compressed. The report names the size of all stored files.
14. Existing tests change only for lists of files, pages and states, for what may be stored, and for the setting for service workers. The report lists each with the reason. No test is weakened.
15. All new end-to-end tests pass 20 times in a row in both browsers at 375 × 667.
16. The report names how long each part of the end-to-end tests took before and after. CI has three parts per browser and stops each after 45 minutes. For 025, the slowest part took 19 minutes on GitHub, 17 of them for its tests.

**Hints**

- Tests must not depend on the fonts, speed or size of this computer. GitHub uses Ubuntu 24.04 on x64. In 025, a test passed everywhere except there. `docs/reports/025-history.md` describes how to run tests in the same Ubuntu.
- **Real page cache:** `chromium.launch({ channel: "chromium", ignoreDefaultArgs: ["--disable-back-forward-cache"] })`, then `history.back()` through `page.evaluate`. `page.goBack()` waits for an event that never comes for a kept page. The old headless mode of Chromium does not keep pages.
- `page.route` of Playwright does not see requests that a service worker answers. `serviceWorkers: "block"` for all other tests keeps them as they are.
- Chromium may refuse a service worker behind a certificate it does not trust, also with `ignoreHTTPSErrors`. `http://localhost` with the port of the app counts as secure there. WebKit keeps the session cookie only with HTTPS. If one browser cannot run a test for such a reason, prove it, run the test in the other one, and say so in the report.
- Offline is not only `setOffline`. Test a stopped server too.
- `icon.svg` has round corners and is transparent outside of them. iOS and maskable icons need a full background. PNG files can be made once with the browser of Playwright and committed. The report says how.
- `.dockerignore` lists what the image gets, so new folders are missing there at first. `deploy/` runs the image, not `next dev`.
- The list of files for the service worker can only be made after `next build`, and has to change its content with every new version.
- `DashboardFiles` serves `.json` and `.js` files with the right type and `Cache-Control: no-cache`, as the contract needs it.
- `login.spec.ts` has a test that nothing is stored. It must stay as strict: name exactly what may be there.
- For the guide, look up the current steps at Apple, Google and Microsoft or Mozilla. Do not write them from memory.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/026-install-and-offline -b task/026-install-and-offline main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

Docker must run. The end-to-end tests start their own stack and remove it. Runs with different numbers in `E2E_STACK` can work at the same time, up to four, with `--fully-parallel` and `--shard=1/3`, `2/3` and `3/3` per browser as in CI. The complete suite then takes about 20 minutes.

Before finishing, run in `dashboard/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npm run e2e`, `npm run screenshots`, and in `backend/`: `./mvnw verify`. Look at the screenshots of all new states yourself, in both modes, and fix what looks wrong.

Commit all your work on your branch, including the report. Do not merge or push. Never use the user's installation or the connector "Sammich". Test data is invented. Remove every container, volume and image you created, and never touch one that you did not start. Keep the worktree.

## 7. Report

Write `docs/reports/026-install-and-offline.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each, for all three parts
2. **What is stored where,** and what removes it
3. **Changed existing tests:** each with its reason
4. **Test output:** the final lines of all checks
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Not tested,** with a checklist for real devices: iOS Safari, Android Chrome, macOS Safari and Linux Chromium
7. **For the architecture document:** what the overseer should add or correct
8. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `026 done` or `026 blocked: <reason>`.
