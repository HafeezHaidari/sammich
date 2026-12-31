# Task 025: History in the dashboard

You are a worker on Sammich, a self-hosted nutrition tracker. This task adds a page on which the owner looks at earlier days, and corrects entries there.

## 1. Goal and context

The dashboard shows only today. Yesterday's forgotten or wrong entry can only be corrected through an AI app. The API has everything: `GET /days`, `GET /days/{date}`, and changing and deleting entries of any day.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard" with "History page" (the contract of this task), "Today screen", "States", "Editing an entry", "Changes without a clear answer", "Design" and "Rules for its code"; "Targets and days"; "Day summary"
3. `docs/reports/020-new-design.md` for the design, `docs/reports/016-dashboard-edit-and-targets.md` and `docs/reports/017-unclear-answers-and-checks.md` for editing
4. `dashboard/src/`, above all `Today.tsx`, `Entries.tsx`, `EntryDialog.tsx`, `Nutrients.tsx`, `Screen.tsx`, `useLoad.ts`, `useToday.ts`, `format.ts`, and `dashboard/e2e/`

## 2. Scope

You may create or change only:

- `dashboard/**`
- `.github/workflows/ci.yml`: only for part 3
- `docs/reports/025-history.md`, and pictures in `docs/reports/025/` if they help

**Commit the three parts separately, in this order.**

**Part 1: a test that fails sometimes.** "never covers a control with the focus or the end of the today screen with 100% text" in `e2e/design.spec.ts` failed once in CI, in WebKit on Linux: after Shift+Tab, "Log out" in the top bar was not visible. The same code passed in the runs before. 60 runs on macOS, with the processor under load, did not show it. The test measures directly after the key press, so perhaps WebKit on Linux scrolls a moment later, but **that is only a guess.**

- Find the cause in Linux, with the image of Playwright for the version in `package-lock.json` or in another way. Measure whether and when the button becomes visible.
- If it becomes visible by itself, the test may wait for it, at most half a second, and the report shows the measurement. If it stays covered, it is a bug of the page: correct the page and not the test.
- If the cause cannot be found, change nothing and say so.

**Part 2: the page `/history`,** as described under "History page". What the today screen and a day of the history have in common, above all editing, exists once and is used by both. The behaviour of the today screen does not change.

**Part 3: CI also runs if only `docs/guides/quick-logging.md` changes.** Its texts are tested in `clients/ios-shortcuts`. All other documents still start nothing. The filter cannot be tried without pushing, so explain in the report with GitHub's documentation why it works.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. No endpoint changes.
- `CLAUDE.md`, all rules. The dashboard calculates no nutrition value: no sums, averages or percentages.

## 4. Non-goals

- No change in the backend, no new endpoint, no new dependency
- No averages, trends, charts over several days, search, export or calendar picker. Weight and trends come after v1.
- No adding of entries, and no change of targets for past days
- No manifest, service worker, installation or offline use. That is the next task.

## 5. Acceptance criteria

1. `npm ci`, lint, type check, unit tests, build and all end-to-end tests pass in Chromium and WebKit at all three sizes.
2. **Week:** the values of each day are those of `GET /days`. Tests cover days without entries, without targets, with only some targets, over a target, with estimates, and a change of targets in the middle of the week, where each day shows its own target.
3. **Dates:** the week starts on Monday and is right around New Year, in a leap year and in both weeks with a clock change. Tests run with a device in `Pacific/Auckland` and in `America/Los_Angeles` against a server in `Europe/Berlin`: the days are those of the server.
4. The current week ends with today. There is no way to a later week. After midnight in the server's timezone, an open page does not call yesterday "today".
5. **Day:** shows the same as the today screen for that date. Changing the amount, changing an estimate, moving to another day and deleting work, also with a lost answer, `NOT_FOUND`, an error 500 and an ended session. The existing tests for the today screen pass unchanged.
6. **Addresses:** a week or a day can be opened directly, reloaded, and reached again by going back, also after the login. A date that is missing, repeated, impossible such as `2026-02-30`, out of range or combined with the other parameter sends nothing and shows the text of the contract. Neither does `../tokens/…`.
7. A slow answer for one week or day never appears under the heading of another.
8. Old data, errors when loading, 429 and no connection look and behave as on the other pages.
9. The navigation with four links fits at 375 px and with 200% text, covers nothing, and is usable with the keyboard.
10. Every new state is in `e2e/states.ts` and passes the existing checks, among them accessibility in both modes. The tests for keyboard, Content Security Policy, console, foreign origins and size of scripts and fonts cover the page. JavaScript of each page stays below 200 KB compressed, and the report names the size.
11. Existing tests change only for the fourth link, the lists of pages and states, and part 1. The report lists each with the reason. No test is weakened.
12. All new end-to-end tests pass 20 times in a row in both browsers at 375 × 667.
13. The report names how long each part of the end-to-end tests took before and after. CI stops a part after 30 minutes.
14. For part 1, the report has the measurement on Linux, with at least 100 runs of the test before and after a change.

**Hints**

- `useToday` drops data that is not of today any more. A day of the history must not be dropped at midnight.
- `Entries` says "Today's meals" and "Nothing is logged for today yet."
- `eatenAt` can be up to 24 hours ahead, so tomorrow can have entries. The page for a day shows them, the week does not.
- Dates without a time are easy to shift by a day with `new Date("2026-12-29")`. Calculate with parts in UTC.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/025-history -b task/025-history main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

Docker must run. The end-to-end tests start their own stack and remove it. Runs with different numbers in `E2E_STACK` can work at the same time, up to four with `--fully-parallel --shard=1/2` and `2/2` per browser. The complete suite then takes about 12 minutes.

Before finishing, run in `dashboard/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npm run e2e`, `npm run screenshots`. Look at the screenshots of all new states yourself, in both modes, and fix what looks wrong.

Commit all your work on your branch, including the report. Do not merge or push. Never use the user's installation or the connector "Sammich". Test data is invented. Remove every container, volume and image you created, and never touch one that you did not start. Keep the worktree.

## 7. Report

Write `docs/reports/025-history.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each, for all three parts
2. **Changed existing tests:** each with its reason
3. **Test output:** the final lines of all checks
4. **Acceptance criteria:** each number with pass or fail and how you checked it
5. **Not tested:** above all real devices
6. **For the architecture document:** what the overseer should add or correct
7. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `025 done` or `025 blocked: <reason>`.

## 8. Correction after the review

The review of commit `2057ddb` found no mistake in the page or in parts 1 to 3. The branch cannot be merged, because CI failed for two reasons. Correct both on the same branch, in the same worktree, as **two separate commits**, and then the report. Sections 1 to 7 stay valid, but change nothing else.

**You may change only** `dashboard/e2e/design.spec.ts`, helpers for it in `dashboard/e2e/fixtures.ts`, the job `e2e` in `.github/workflows/ci.yml`, and `docs/reports/025-history.md`.

**A. The new test depends on the fonts of the computer.** "a font that arrives late does not push the control with the focus below the navigation" failed on GitHub in all five runs that ended, in both browsers and at all sizes, always the same way:

```text
expect(await top()).toBeGreaterThan(before + 20)
Expected: > 1065.5
Received:   1045.5
```

So nothing moved: the font that is shown first needs as many lines there as the one that arrives late. GitHub uses Ubuntu 24.04 with `fonts-liberation` and what `playwright install --with-deps` adds. The page did nothing wrong, but the test cannot prove anything there.

- The test must make sure by itself that the control moves, with any installed fonts. One way is to change the stylesheet in the answer, so that the first font has a width the test decides. Choose what is simplest.
- It must still prove that the control moved, and still fail in WebKit without the correction in `Screen.tsx`. Do not remove or loosen either check, and do not skip the test anywhere.
- Look for other new tests that depend on installed fonts in the same way.

**B. A part of the end-to-end tests can take longer than 30 minutes.** The part WebKit 1 was stopped. A slow package server needed 18 minutes for the installation of the browser. Independent of that, WebKit 2 needed 25 minutes for its tests, and the next task adds more.

- Divide the tests of each browser into three parts instead of two, and set the limit of the job to 45 minutes. Correct names and comments that say "half".
- All tests must still run exactly once per browser.

**Acceptance criteria of the correction**

1. The test of A passes 20 times in a row in both browsers at all three sizes on macOS, and in Linux with two different sets of fonts: the image of Playwright, and Ubuntu 24.04 prepared as in the job `e2e`, with `npx playwright install --with-deps`. The report names the fonts that were shown first in each.
2. With the correction in `Screen.tsx` taken out for a moment, it fails in WebKit in all of these environments, 3 of 3 times each. In Chromium it may pass, because Chromium corrects the position itself.
3. In the same Ubuntu 24.04, `design.spec.ts` and `history.spec.ts` pass completely in both browsers. That is the closest to GitHub without pushing.
4. For each browser, the lists of the three parts (`--list`) together have exactly the tests of the complete list, none twice. The report has the numbers.
5. Lint, type check, unit tests, build and all end-to-end tests pass, run with the new division.

**Report:** add a section "Correction after the review" to `docs/reports/025-history.md` with changes, results for each criterion above, and what was not tested. Correct statements in the rest of the report that are no longer true.

End your reply to the user with one line: `025 done` or `025 blocked: <reason>`.
