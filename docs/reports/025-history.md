# Report 025: History in the dashboard

The page `/history` shows the days of a week, and an earlier day whose entries can be changed and deleted as on the today screen. The test that failed sometimes is explained: it looked too early, **and it also hid a real bug of the page, which is corrected.** CI also starts for `docs/guides/quick-logging.md`. The first version failed in CI for two reasons, see [Correction after the review](#correction-after-the-review). The corrected version was not pushed, so CI has not run with it.

![Week at 375 px](025/week-375.png)
![Week at 1280 px](025/week-1280.png)

The navigation in the middle of the first picture comes from taking a picture of the whole page. On a screen it is at the bottom.

## Changes

**Part 1, commit `Keep a control with the focus in view when a font arrives late`**

| File | Change |
|---|---|
| `dashboard/e2e/design.spec.ts` | waits up to 500 ms until the control with the focus can be seen; new test with fonts that arrive late |
| `dashboard/src/components/Screen.tsx` | scrolls to the control again when the fonts have arrived |
| `dashboard/vitest.setup.ts` | jsdom has no `document.fonts`, so the unit tests get one |

**Part 2, commit `Add the history page`**

| File | Change |
|---|---|
| `src/app/history/page.tsx`, `src/components/HistoryPage.tsx` | the page: week, day, address that is not valid |
| `src/components/DayScreen.tsx` | a day with its entries, messages and the dialog, moved out of `Today.tsx`. Today and history both use it. |
| `src/components/Today.tsx` | only what belongs to today: its data and logging out |
| `src/components/DataTime.tsx` | time of the data and "Refresh", moved out of `Today.tsx` |
| `src/components/Entries.tsx`, `Nutrients.tsx` | heading and empty text are given from outside; `Macro` can also show kcal |
| `src/components/Screen.tsx`, `Icons.tsx` | fourth link with an icon, and an own text for the heading |
| `src/lib/dates.ts` | valid days, adding days, Monday of a week, all in UTC |
| `src/lib/history.ts`, `useHistory.ts` | reads the address, builds the links, loads a week or a day |
| `src/lib/useLoad.ts` | `isOver` became `expire`: data can also stay with a change, not only disappear |
| `src/lib/api.ts` | `loadSummary`, `loadDay`, `loadDays` |
| `src/lib/useSearch.ts` | the query of the address, moved out of `ConnectPage.tsx` |
| `e2e/history.spec.ts`, `e2e/fixtures.ts`, `e2e/states.ts` | 21 tests, helpers, 15 states |
| `src/lib/dates.test.ts`, `history.test.ts`, `useHistory.test.ts` | unit tests |

**Part 3, commit `Run CI when the guide for quick logging changes`:** `.github/workflows/ci.yml`, see below.

## Part 1: the measurement on Linux

Image `mcr.microsoft.com/playwright:v1.66.1-noble` on arm64, with the version of `package-lock.json`. CI uses x64.

**Cause 1, the failure seen in CI.** WebKit does not scroll while a control gets the focus, but in a task after that. The time from the event `focusin` until "Log out" was visible:

| Where | Tries | Visible at the event | Test looked too early | Median | Longest |
|---|---|---|---|---|---|
| WebKit, Linux | 80 | 0 | 2 | 1 ms | 4 ms |
| WebKit, Linux, 0.7 processors | 120 | 0 | 1 | 1 ms | 75 ms |
| WebKit, macOS | 80 | 0 | 0 | < 1 ms | 1 ms |
| Chromium, Linux | 80 | 80 | 0 | 0 ms | 0 ms |

It always became visible by itself, so the test may wait. The guess in the task was right.

**Cause 2, a bug of the page.** The repeated runs also failed at "Edit", walking forwards, and waiting did not help. The recording: the button got the focus at 551 to 595 px, above the navigation at 611 px. Then the fonts arrived, the names above took more lines, and the button moved to 599 to 643 px and stayed below the navigation. Chromium usually corrects this itself, but not in every environment (see the correction below). WebKit does not. This can happen to a user of the keyboard who is faster than the fonts. `Screen` now scrolls again when `document.fonts.ready` resolves, if the control still has the focus. A new test holds the fonts back. Without the correction, it fails in WebKit in 3 of 3 runs. Its first version needed fonts like those of macOS or of Playwright's image, and failed on GitHub.

**The test "… today screen with 100% text" in WebKit on Linux:**

| Version | Runs | Failed at "Log out" | Failed at "Edit" |
|---|---|---|---|
| before | 120 | 10 | 6 |
| only the test waits | 120 | 0 | 3 |
| the page is corrected too | 160 | 0 | 0 |

An earlier run of the old version with 1.5 processors passed 20 of 20.

## Part 3: why the filter works

```yaml
paths: ["**", "!docs/**", "!**.md", "docs/guides/quick-logging.md"]
```

From GitHub's [workflow syntax](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax):

- `paths` and `paths-ignore` cannot be used together for one event, and including and excluding needs `paths` with `!`. So `paths-ignore` had to go.
- The order decides: a negative pattern after a match excludes a file, and a positive one after that includes it again. The guide is therefore last.
- The workflow runs if at least one changed file is included. Before, it ran if at least one was not ignored, which is the same.
- `**` matches every character, also `/`. Path filters still do not apply to tags.

A script that applies these rules to all 472 tracked files gives the same answer as before for each, except for `docs/guides/quick-logging.md`. The script is my own reading of the rules, not GitHub's code.

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| `design.spec.ts`: "never covers a control …" | waits up to 500 ms; also runs for a week and a day | part 1; list of pages |
| `design.spec.ts`: "fonts of the …", "the picture is small …" | history added | list of pages |
| `quality.spec.ts`: "everything works with the keyboard" | "History" in both lists of links | fourth link |
| `quality.spec.ts`: "no violation of the policy …" | also opens a week, a day and an address that is not valid | list of pages |
| `quality.spec.ts`: "scripts of the …" | history added | list of pages |
| `format.test.ts` | one new case for the weekday | new function; the others are unchanged |

`today.spec.ts`, `entries.spec.ts` and `useToday.test.ts` are unchanged. In `fixtures.ts`, `log` now calls the new `logOn`.

## Test output

Node 24.24.0, macOS with Apple silicon.

```text
npm ci               added 422 packages, found 0 vulnerabilities
npm run lint         no errors, no warnings
npm run typecheck    no errors
npm test             Test Files 16 passed (16), Tests 313 passed (313)
npm run build        Compiled successfully
npm run e2e          1665 passed, 3 skipped, 0 failed, in the four parts CI had then
npm run screenshots  216 passed (3.9m)
```

The skipped tests are the existing one for the safe areas, which only Chromium can do.

**Time of each part,** all four at the same time on this computer:

| Part | Before | After |
|---|---|---|
| chromium 1/2 | 353 passed, 10.7 min | 417 passed, 11.7 min |
| chromium 2/2 | 352 passed, 10.7 min | 417 passed, 11.7 min |
| webkit 1/2 | 351 passed, 12.2 min | 415 passed, 13.4 min |
| webkit 2/2 | 351 passed, 12.2 min | 416 passed, 13.5 min |

Each part takes about 10% longer. On GitHub, WebKit 2/2 needed 25 minutes for its tests, and WebKit 1/2 was stopped after 30. CI now has three parts per browser, see the correction.

**New tests, 20 times at 375 × 667** (43 per browser):

| Run | Result |
|---|---|
| webkit | 860 of 860 passed |
| chromium, first half | 430 of 430 passed |
| chromium, second half | 429 of 430 passed |
| chromium, second half again, complete | 430 of 430 passed |

The one failure was "accessibility of history-day-entry-moved": Chromium drew no picture for 30 seconds while the test waited for a button to stand still. The load of the computer was 59 with 8 processors at that time, because macOS was working in the background next to four test stacks. The page has no animation there. I take this for an overload, but cannot prove it.

The new tests and the one of part 1 also passed 3 times in WebKit on Linux (135 of 135).

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | pass | output above |
| 2 | pass | "a week with every kind of day …" compares each text and bar with `GET /days` |
| 3 | pass | "weeks start on Monday …" in three timezones: New Year 2020/21 and 2024/25, February 2024, both clock changes of 2026. Unit tests for the rest. |
| 4 | pass | "the current week ends with today …", "a week that has not started …", "after midnight …" |
| 5 | pass | "a day shows the same as the today screen" and three tests for editing. Existing tests unchanged. |
| 6 | pass | "reloading and going back …", "an ended session …", "an address that is not valid sends nothing" with 18 addresses |
| 7 | pass | "a slow answer never appears …". Each week and day is also a new page load. |
| 8 | pass | "errors and old data of a week / day" |
| 9 | pass | accessibility checks with 200% text, "never covers …" for a week and a day |
| 10 | pass | 15 new states. **JavaScript of `/history`: 154,711 bytes** compressed, the same as every other page. Fonts: 74,260 bytes. |
| 11 | pass | table above |
| 12 | pass on the second run | one failure in the first run, see above |
| 13 | pass | table above |
| 14 | pass | part 1 |

All new states were looked at in both modes and both sizes. Two things were corrected: the space above the button for the current week, and a heading that moved when loading ended.

## Not tested

- real devices, Safari and Chrome themselves, and screen readers
- CI on GitHub with the correction, x64 on Linux
- going back to a page that the browser kept in memory (back/forward cache). Playwright does not use it, so only a unit test covers it.
- a real midnight on the server. The tests move the clock of the browser.

## For the architecture document

1. **A week after the current one** is a real date, but has nothing to show. The page says "This week has not started yet." and links to the current week.
2. **A day after today** can be opened up to 2099. It has no link to the next day, and "Week" leads to the current week.
3. **A day without targets** says "There are no targets for this day.", without a button, because targets cannot start in the past.
4. **Any other parameter** makes the address not valid, also next to a valid one.
5. **After midnight** the history keeps its data, but does not call the day "today" any more, and loads once.
6. **The first week** of the API is linked as `?week=2000-01-01`, because its Monday is before the first valid day.
7. Under "Rules for its code": `DayScreen` is the day for today and history. A control with the focus is also scrolled into view when the fonts arrive.
8. `docs/STATUS.md` and `docs/INDEX.md` were not in the scope and need this task.

## Deviations

- Part 1 changes `Screen.tsx` too, because the task asks to correct the page if a control stays covered.
- The weekday is shown in English next to each date, like all other texts.
- A day without entries shows only "Nothing is logged.", without its targets.
- `ConnectPage.tsx` changed by a few lines, so that reading the address exists once.
- The end-to-end tests ran from a copy of the worktree, so that files could be edited during a run. The copy was compared with the worktree afterwards: `src/` and `e2e/` are the same.

## Open problems

- If the browser kept the **today screen** in memory, going back to it can show values from before a change in the history, until the owner refreshes it or returns to the tab later. The history itself loads again in this case. The today screen was not to change. The correction would be to move `useRefreshAfterReturn` into `useLoad`.
- Docker's build cache has grown. It is shared with other projects, so it was not cleared. All containers, volumes, networks and images of this task are removed.

## Correction after the review

CI failed for the version above for two reasons. Both are corrected, each in its own commit. The page itself did not change.

### Changes

**A, commit `Make the test with late fonts independent of installed fonts`:** `dashboard/e2e/design.spec.ts`. The test changes the stylesheet in the answer, so that the fonts of the page arrive at twice their size (`size-adjust: 200%`). They then need more lines than any usual font that was shown first. Both checks, that the control moved and that it can be seen, are the same as before.

**B, commit `Divide the end-to-end tests of each browser into three parts`:** `.github/workflows/ci.yml`. Three parts per browser instead of two, 45 minutes instead of 30, and the name of the step.

### The cause of A

How far the button moved in the document, measured in both browsers with the same results:

| Environment | Shown first | Old test | New test |
|---|---|---|---|
| macOS | the system font (SF) | 48 px | 365 px |
| Playwright's image `v1.66.1-noble` | WenQuanYi Zen Hei | 144 px | 461 px |
| Ubuntu 24.04 with `npx playwright install --with-deps` | DejaVu Sans | **0 px** | 317 px |

Chromium named the font itself. In WebKit on Linux, the width of three texts was compared with every installed font, and only this family had the same width. On macOS, WebKit has the same widths as Chromium. The old test fails in this Ubuntu in both browsers with the value from GitHub, `Received: 1045.5`.

### Acceptance criteria of the correction

| # | Result | How it was checked |
|---|---|---|
| 1 | pass | 20 times in both browsers at three sizes: 120 of 120 on macOS, in Playwright's image, and in Ubuntu 24.04 |
| 2 | pass | without the correction in `Screen.tsx`, WebKit failed 9 of 9 (3 per size) in each of the three environments, always because the control could not be seen. Chromium passed 9 of 9 on macOS and in Ubuntu, and failed 9 of 9 in Playwright's image. |
| 3 | pass | `design.spec.ts` and `history.spec.ts` in Ubuntu 24.04: Chromium 153 passed, WebKit 150 passed and 3 skipped (safe areas, only possible in Chromium) |
| 4 | pass | for each browser, 278 + 278 + 278 = 834 tests, the complete list has 834. Sorted, both lists are the same, and no test is there twice. |
| 5 | pass | lint and type check without errors, 313 unit tests, build, and all end-to-end tests: 1665 passed, 3 skipped, 0 failed |

In Playwright's image, Chromium does not correct the position itself, so the correction in `Screen.tsx` also helps there. The reason was not examined.

**Time of each part** on macOS, at most four at the same time:

| Part | Result | Time |
|---|---|---|
| chromium 1/3 | 278 passed | 8.7 min |
| chromium 2/3 | 278 passed | 8.6 min |
| chromium 3/3 | 278 passed | 7.4 min |
| webkit 1/3 | 277 passed, 1 skipped | 10.3 min |
| webkit 2/3 | 277 passed, 1 skipped | 10.2 min |
| webkit 3/3 | 277 passed, 1 skipped | 8.6 min |

**Other new tests that depend on installed fonts:** none was found. All others only need a layout that works with every font, not two fonts that differ. They were read for this, and those of `design.spec.ts` and `history.spec.ts` passed with DejaVu Sans.

### Not tested

- GitHub itself. Both Linux environments ran on arm64, GitHub uses x64.
- `quality.spec.ts` with the new history states in Ubuntu. It ran on macOS.
- the time of the three parts on GitHub

### Deviations

- The task suggests giving the first font a fixed width. The test widens the late fonts instead, because that needs only one replacement and no additional font. A first font with letters more than twice as wide would still make the test fail, not pass wrongly.
- In Linux, the tests ran in a container, and the stack in Docker next to it. A forwarded port connected them.
