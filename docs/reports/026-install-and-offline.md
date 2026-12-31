# Report 026: Install the dashboard and open it offline

The dashboard can be installed, opens without a connection, and then shows the last known day of today, always marked as old. Every page loads its data again after going back. All 16 criteria pass, with one note on criterion 14: four existing tests had to change for a reason it does not list. Real devices were not tested.

## Changes

**Part 1, commit `Load the data of every page again after going back`**

| File | Change |
|---|---|
| `dashboard/src/lib/useLoad.ts` | loads again when the browser shows a kept page. A request from before leaving is stopped, because its answer could have the old values. Nothing is sent after a decision on `/connect`, after a 401, or while a change is running. |
| `src/lib/useHistory.ts` | its own solution is removed |
| `src/lib/useLoad.test.ts`, `e2e/going-back.spec.ts` | new. The second one uses Chromium's real page cache. |

**Part 2, commit `Make the dashboard installable`**

| File | Change |
|---|---|
| `dashboard/public/manifest.json`, `public/icons/` | manifest, icons with 192 and 512 px, maskable icon |
| `src/app/apple-icon.png` | 180 px without transparency. Next.js adds its link by the name of the file. |
| `src/app/layout.tsx` | link to the manifest, and `theme-color` for both modes, read from `globals.css` during the build. So `globals.css` stays the only place of the colour. |
| `scripts/make-icons.mjs` | draws the icons once, see below |
| `e2e/install.spec.ts` | new |
| `backend/src/test/java/sammich/dashboard/DashboardInstallationTests.java` | headers of the new files. The backend's code did not change. |
| `docs/guides/install-dashboard.md`, `README.md`, `.dockerignore` | guide, link, new folder for the image |

**Part 3, commit `Open the dashboard without a connection`**

| File | Change |
|---|---|
| `dashboard/scripts/service-worker.js` | the service worker |
| `scripts/make-service-worker.mjs` | runs after `next build` and writes `out/sw.js` with the version and the list of all files with their hashes |
| `src/lib/storedDay.ts` | the only module that uses the browser's storage |
| `src/lib/useLoad.ts`, `useToday.ts` | show the stored day if loading fails, and load again when the connection comes back |
| `src/lib/api.ts` | removes the stored day with every 401 and after the logout |
| `src/lib/serviceWorker.ts`, `src/components/Dashboard.tsx` | register the service worker, except on `/connect`; remove a day that is over on every page |
| `src/components/ErrorMessage.tsx` | 502, 503 and 504 say "Sammich cannot be reached." |
| `src/lib/format.ts`, `history.ts` | `todayAt` moved to `format.ts`, unchanged |
| `e2e/offline.spec.ts`, `proxy.ts`, `stack.ts` | new tests with a proxy that can stop, answer 502, never answer, or switch to a second build |
| `package.json`, `.dockerignore`, `playwright.config.ts`, `e2e/states.ts` | build step, files for the image, setting for service workers, four new states |

**Correction, commit `Repeat a test for going back only if Chromium dropped the page`:** see "Ubuntu" below.

**The icons** were drawn once with `node scripts/make-icons.mjs`: Chromium of Playwright takes a picture of `icon.svg` in each size. For the icon of iOS and the maskable one, the round corners of the background are removed, so that it fills everything. The logo itself needed no change: it reaches 33% of the width from the middle, and 40% are safe.

**How two versions stay apart:** the browser compares each file with its hash while storing it and refuses one from another version. `cache.addAll` stores all files or none. The service worker only looks into the cache of its own version. Everything else has a hash in its name.

## What is stored where

| Where | What | Removed by |
|---|---|---|
| Cache `sammich-<version>` | 31 files, 963,170 bytes (about 472 KB sent): four pages, everything in `/_next/static/`, `manifest.json`, `icon.svg`, `apple-icon.png` and three icons | the next version, after all of its files are stored |
| `localStorage`, key `sammich.today` | `{"day": …, "arrivedAt": …}`: the last answer the today screen has shown | logout, every 401 on any page, its date being over, a value that is not valid |

Not stored: `/connect`, the 404 page and the `.txt` files of Next.js, which the dashboard does not use. Nothing is in `sessionStorage`, IndexedDB or cookies that scripts can read.

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| `login.spec.ts`: "leaves nothing in the browser's storage or the address", now "leaves only the day …" | names the only key and compares its whole content with the API | what may be stored. **It is stricter now:** the old `toMatchObject({ local: {} })` accepted any content. |
| `today.spec.ts`: "no connection keeps the data …", `history.spec.ts`: "errors and old data of a week / day", `connect.spec.ts`: "errors when loading are explained …" | `reconnectInVain` instead of `setOffline(false)` | the page now loads by itself when the connection comes back, so the button "Try again" was gone before the click. The helper lets that one request fail. All expectations are the same. See "Deviations". |
| `quality.spec.ts`: "no violation of the policy …" | ignores exactly one text, `Service Worker registration blocked by Playwright` | setting for service workers. `offline.spec.ts` checks the console with a service worker. |
| `states.ts` | `today-unreachable`, `today-stored`, `today-stored-empty`, `today-stored-server-error` | list of states |
| `playwright.config.ts` | `serviceWorkers: "block"` | setting for service workers |

`proxy.ts` became a class that `offline.spec.ts` uses too. For all other tests it does the same as before.

## Test output

Node 24.24.0, macOS with Apple silicon.

```text
npm ci               added 422 packages, found 0 vulnerabilities
npm run lint         no errors, no warnings
npm run typecheck    no errors
npm test             Test Files 19 passed (19), Tests 359 passed (359)
npm run build        Compiled successfully
npm run e2e          1884 passed, 48 skipped, 0 failed, in the six parts of CI
npm run screenshots  224 passed (3.9m)
./mvnw verify        Tests run: 1378, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS
```

**Skipped tests:** going back in WebKit (30) and Chromium's check of the installation in WebKit (3), the second build at the two other sizes (12), and the existing one for the safe areas in WebKit (3).

**Time of each part,** at most four at the same time on this computer:

| Part | Before | After |
|---|---|---|
| chromium 1/3 | 278 passed, 8.9 min | 322 passed, 9.9 min |
| chromium 2/3 | 278 passed, 8.9 min | 319 passed, 9.6 min |
| chromium 3/3 | 278 passed, 7.8 min | 319 passed, 8.0 min |
| webkit 1/3 | 277 passed, 10.5 min | 310 passed, 11.2 min |
| webkit 2/3 | 277 passed, 10.5 min | 307 passed, 11.1 min |
| webkit 3/3 | 277 passed, 9.1 min | 307 passed, 9.2 min |

"Before" for 3/3 was measured a second time, because I had removed the stacks of the first run by mistake. The slowest part on GitHub took 19 minutes in 025, so the limit of 45 minutes leaves enough room.

**New and changed tests, 20 times at 375 × 667:** Chromium 980 of 980, WebKit 760 of 760 (110 skipped in each half). `going-back.spec.ts` was corrected after that and passed again 20 times (200 of 200).

**Ubuntu 24.04** in a container on arm64, with the browsers from `npx playwright install --with-deps`. This found a problem that macOS did not show:

- **Chromium dropped a kept page** in 3 of 80 tests, with the reason `IgnoreEventAndEvict`. The owner just gets a new page then, but the test proves nothing. Such a test now starts again. Any wrong value still fails at once. Afterwards, 100 of 100 passed.
- All new tests passed 2 times in both browsers, and the tests with a second build 5 times.
- For the second build, the copy of the test in the container used another folder. In the shared folders of Docker Desktop, files that Node copies cannot be read (mode 200). On the container's own disk they have the normal mode 644.

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | pass | output above |
| 2 | pass | `going-back.spec.ts` in Chromium with its real page cache: changes on the four pages, logout, ended session, `/connect`, token. **On the old code, 7 of its 10 tests fail.** The three others already worked: twice the history, and the token. |
| 3 | pass | `install.spec.ts`: `Page.getInstallabilityErrors` names nothing, except that a window of Playwright counts as incognito, and `Page.getAppManifest` has no error. Sizes, transparency and the safe zone are measured from the pixels. I looked at all four pictures. |
| 4 | pass | "every page opens …" three times: without a connection, with a stopped server, with 502. Seven addresses, three with parameters. "a server that never answers …" covers the 5 seconds. |
| 5 | pass | 30 seconds before and 5 seconds after midnight, on devices in Berlin, Auckland and Los Angeles. A unit test does it to the millisecond, also with a wrong clock. "… removed on every page" |
| 6 | pass | "the page loads by itself …" for today and targets, with the event of the browser |
| 7 | pass | "only the static files and one day are stored" compares the complete list of caches and storages, and searches all content for password, token and the ID of `/connect` |
| 8 | pass | the storage is read in the moment the login appears: after a logout, and after a revoked session on today, history (week and day), targets, tokens and `/connect` |
| 9 | pass | "the page for agreeing …": no registration and no cache after a visit with login. With an active service worker, the answer still comes from the server, also a 502. |
| 10 | pass | three tests with a second real build in a second container: update, a connection that breaks, and a server that still has a page of the old version. The old version stays complete, and later the new one replaces it. |
| 11 | pass | policy compared for every page. No violation or error of a script while offline, no request to another origin. With a connection, nothing at all is in the console. Without one, browsers report the failed requests themselves. |
| 12 | pass | 9 broken values in the browser, 21 in a unit test; no storage, full storage, no service workers, no caches |
| 13 | pass | four new states. **JavaScript of each page: 155,590 bytes** compressed (154,711 in 025). Stored: **31 files, 963,170 bytes**. |
| 14 | pass, with a note | table above. Four tests changed because of criterion 6, which the list of reasons does not name. |
| 15 | pass | table above |
| 16 | pass | table above. Each part takes up to one minute more. |

All new states were looked at in both modes and both sizes. Nothing had to be corrected.

## Not tested

- **real devices** and browsers other than Chromium and WebKit from Playwright: Safari, Chrome for Android, Edge, Firefox
- going back with the real page cache of WebKit, which Playwright cannot turn on. Unit tests cover the events.
- the installation itself, and how the icons look on a home screen
- the steps in the guide. They come from the pages of Apple, Google and Microsoft. Mozilla's pages could not be read by a program, so the guide only links to them.
- CI on GitHub

**Checklist for real devices,** each with a throwaway or the real installation behind HTTPS:

| | iOS Safari | Android Chrome | macOS Safari | Linux Chromium |
|---|---|---|---|---|
| Install as in the guide. Are the names of the buttons right? | | | | |
| Icon: no white or black edge, logo complete, sharp | | | | |
| Opens in its own window, without the bar of the browser | | | | |
| Bar at the top has the colour of the page, light and dark | | | | |
| Nothing is below the notch or the home indicator | | | | |
| Log in, close the app completely, open it again: still logged in | | | | |
| Airplane mode, open the app: today with "Old data" and the right time | | | | |
| History, Targets and Tokens open and say that Sammich cannot be reached | | | | |
| Airplane mode off: the page loads by itself | | | | |
| Stop the server, open the app: old day, after some seconds | | | | |
| Airplane mode over midnight: yesterday is not shown | | | | |
| Change an entry in the history, go back with the gesture: new value | | | | |
| Log out, airplane mode, open the app: no values | | | | |
| Update the server, open the app: works, then again in airplane mode | | | | |
| Connect an AI app: `/connect` opens, also when it opens inside of the installed app | | | | |

## For the architecture document

1. **Stored day only without an answer from Sammich:** it is shown if Sammich cannot be reached or answers with a 5xx, not after a 403 or 429. A valid session never gets a 429 here, so its owner may be logged out.
2. **502, 503 and 504** say "Sammich cannot be reached.", because they come from a proxy in front of it. The `kind` stays `server`.
3. **A day from the future** (the clock of the device was set back) is not shown, because nobody knows how old it is.
4. **"When the connection comes back"** means the event `online` of the browser. A server that was stopped and works again causes none. Then "Try again", or returning to the tab after 30 seconds, helps.
5. **Not in the cache:** `/connect`, the 404 page and the `.txt` files of the export.
6. **"Going back"** no longer needs "until then only the history".
7. "Rules for its code": only `src/lib/storedDay.ts` uses the browser's storage. `public/manifest.json` has the light colour of the page, and `install.spec.ts` compares it with `globals.css`.
8. `docs/STATUS.md` and `docs/INDEX.md` were not in the scope. The index needs the new guide.

## Deviations

- **Four existing tests changed for a reason that criterion 14 does not list:** criterion 6 makes the page load by itself, so they could not stay as they were. Nothing they expect was removed.
- `todayAt` moved to `format.ts`. Otherwise `api.ts` and `history.ts` would import each other.
- The three tests with a second build run once per browser, at 375 × 667, because the size of the screen changes nothing there. At the other sizes they are skipped.
- `offline.spec.ts` uses `http://localhost` in Chromium and HTTPS in WebKit, as the task suggests.
- `going-back.spec.ts` starts a test again, up to 5 times, but only if Chromium says that it did not keep the page. See "Ubuntu".
- The guide has no steps for Firefox, only links.
- The end-to-end tests ran from copies of the worktree, so that files could be edited during a run.

## Open problems

- **Two tabs:** if one tab logs out in the moment in which another gets a valid answer for today, that tab stores the day again. Its next request gets a 401 and removes it.
- **Offline after a logout:** a page that the browser kept in memory from before the logout still shows its values if the owner goes back to it without a connection, marked as old. Without the server's answer the page cannot know about the logout.
- Docker's build cache has grown. It is shared with other projects, so it was not cleared.
