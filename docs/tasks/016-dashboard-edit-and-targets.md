# Task 016: Edit entries and targets in the dashboard

You are a worker on Sammich, a self-hosted nutrition tracker. The dashboard shows today, but nothing can be changed there yet. This task adds editing, and fixes one bug of the login.

## 1. Goal and context

The owner corrects or deletes an entry on the phone in a few seconds, and sees and changes the targets without Claude. All endpoints for this exist. Today, an ended session also counts as a failed attempt every time the dashboard is opened, because the browser keeps its cookie, and ten of them block the login for 15 minutes.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard" (with the new parts "Editing an entry" and "Targets page"), "Entries", "Targets and days", "Authentication", "Protection against abuse", "Errors"
3. `docs/DECISIONS.md`: "Dashboard, second part", "Dashboard"
4. `docs/reports/014-dashboard-today.md`: "Patterns" and "Deviations"
5. `dashboard/src/`, `dashboard/e2e/`, `backend/src/main/java/sammich/auth/`

## 2. Scope

You may create or change only:

- `dashboard/**`
- `backend/src/main/java/sammich/auth/**` and `backend/src/test/java/sammich/**`, only for removing the cookie of an invalid session
- `README.md`, only the sentence about `npm run screenshots`
- `docs/reports/016-dashboard-edit-and-targets.md`

Build the following.

**Cookie of an ended session** (backend)
- As described under "Authentication": the 401 or 429 for an invalid session cookie also removes the cookie. This includes requests that the firewall rejects, for example with `//` in the path.
- Every other answer leaves the cookie alone: a 403, an error 500 or a failed database query, a request with an `Authorization` header, and a request without the cookie.
- The first request with an ended session still counts as one failed attempt.

**Edit and delete an entry** (today screen)
- As described under "Editing an entry".

**Targets** (new page `/targets`)
- As described under "Targets page". The today screen links to it. Its note for missing targets links there as well, and still mentions Claude.
- Both pages use the same login. After logging in on `/targets`, the owner is on `/targets`.

**Unreliable keyboard test**
- "everything works with the keyboard" in `e2e/quality.spec.ts` fails in Chromium in about one of ten runs. It presses Tab while the day is still loading, when the button "Refresh" does not exist yet. The app is fine. Wait for the day ("As of") before the first Tab.

**Screenshots**
- `npm run screenshots` writes to `dashboard/screenshots/`, which Git ignores. The pictures in `docs/reports/014/` stay as they are.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. The contracts are settled. The endpoints for entries and targets do not change.
- "Rules for its code" under "Dashboard". The dashboard displays and passes on values, and calculates none. Limits come from the server's error messages and are not repeated in the dashboard.
- `CLAUDE.md`, all rules. Nothing about meals, targets or credentials in the browser's storage, console or address.

## 4. Non-goals

- No logging of new meals, no undo, no editing of products, no editing in servings
- No suggestion of targets, no history of past targets, no other days than today
- No tokens, settings, manifest, service worker or offline changes
- No new runtime or development dependency, no new REST endpoint, no migration

## 5. Acceptance criteria

1. `npm ci`, lint, type check, unit tests, build and all end-to-end tests pass in Chromium and WebKit at all three sizes. `./mvnw verify` passes.
2. Existing tests change only where this task changes the behaviour: the checks that no 401 or 429 sets a cookie, the order of the Tab key, the unreliable keyboard test, and texts and links named here. The checks for the cookie stay in place for every request without an invalid session cookie. The report lists each changed test with the reason.
3. Backend tests: an invalid, a revoked and an expired session cookie, a token of another kind in the cookie, and two session cookies each get 401 with the removal, and 429 with the removal when blocked. The attributes equal those of the logout. Each case under "leaves the cookie alone" has a test, also a failing database.
4. An end-to-end test ends the session, then opens the dashboard 12 times. Only one request in total carries the ended session, and logging in works afterwards.
5. End-to-end tests against the real stack cover: a new amount, a new time, a new time on another day, all fields of an estimate, and deleting with and without confirmation. Each compares the screen with the API afterwards.
6. Only changed fields are sent. A test changes only the amount and checks that `eatenAt` is the same to the microsecond in the database. Another changes only the time of an estimate and checks that its stored values, with 2 decimals, are the same.
7. Times are shown and entered in the server's timezone, also if the device is in another one. A test uses a device in `America/New_York`.
8. Numbers can be entered with a comma or a point as decimal separator. `1.234` and `1,234` are refused with a message and never sent, because they could mean one thousand. Unit tests cover this, empty input, signs, spaces and exponents.
9. A refresh that was already running never brings back old values after a change. A unit test controls the order of the answers.
10. While a dialog is open, a refresh, returning to the tab and midnight neither close it nor lose what was typed.
11. Tests cover for writing: no connection, an error 500, a 401, a rejected value next to its field, and an entry that no longer exists. After the first two, the input is still there and can be sent again. A failed refresh after a successful change says that the data is old, not that the change failed.
12. A double click or a repeated Enter sends one request.
13. End-to-end tests for targets cover: none, all four, only some, a later start date, replacing, deleting upcoming ones, removing all after a confirmation, both warnings, and rejected values. After a change from today on, the today screen shows it.
14. Every new state is in `e2e/states.ts` and passes the existing checks: Axe in both modes, 200% text, targets of at least 44 px. The keyboard test covers editing, deleting and saving targets, and checks where the focus is after closing a dialog, after deleting, and after an error.
15. The test for the Content Security Policy, the console and foreign origins covers `/targets` and an open dialog. JavaScript of each page is below 200 KB compressed, and the report names both sizes.
16. `git status` is clean after `npm run screenshots`.
17. The keyboard test and all new tests for dialogs and forms pass 20 times in a row in both browsers at 375 × 667, with `--repeat-each=20`.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/016-dashboard-edit-and-targets -b task/016-dashboard-edit-and-targets main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

The end-to-end tests start their own stack and remove it. Runs with different numbers in `E2E_STACK` can work at the same time, for example one per browser.

Before finishing, run in `dashboard/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npm run e2e`, `npm run screenshots`. In `backend/`: `./mvnw verify`.

Look at the screenshots of all new states yourself, in both modes, and fix what looks wrong. Commit all your work on your branch, including the report. Do not merge or push. Never print passwords or tokens. Remove every container, volume and image you created. Keep the worktree.

## 7. Report

Write `docs/reports/016-dashboard-edit-and-targets.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each
2. **Patterns:** in at most ten lines, how later screens build forms, dialogs and new pages
3. **Changed existing tests:** each with its reason
4. **Test output:** the final lines of all checks
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Not tested on real devices:** what emulation cannot show, for example the on-screen keyboard over a dialog
7. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `016 done` or `016 blocked: <reason>`.
