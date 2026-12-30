# Report 017: Changes without a clear answer, log limits and checks in CI

All 11 acceptance criteria pass locally. CI has not run, because nothing was pushed.

## Changes

| File | Content |
|---|---|
| `dashboard/src/lib/useLoad.ts` | the one place for the rule: `isUpToDate` says whether a form may compare with the data, `refreshIfOld` loads it again |
| `dashboard/src/lib/entryForm.ts` | `changesOfEdited`: what to send for the fields the user has edited |
| `dashboard/src/components/EntryDialog.tsx` | remembers which fields were edited. Its own rule for uncertain changes is gone. |
| `dashboard/src/components/TargetsForm.tsx` | compares only with targets that are up to date |
| `dashboard/src/components/TargetsPage.tsx`, `Today.tsx` | load again after a change without a clear answer, or when its dialog closes |
| `dashboard/e2e/` | 9 new tests, 1 new state (`targets-old-not-edited`), `loseAnswer` in `fixtures.ts` |
| `compose.yaml`, `deploy/compose.yaml` | log driver `local` with `max-size: 5m` for `app` and `db` |
| `.github/workflows/ci.yml` | new job `scripts`, which `publish` needs. `e2e` runs each browser in two parts. |

10 new unit tests are next to the files in `lib/` and `components/`. `shellcheck` found nothing, so no script was changed.

## The rule

1. Data is old from a change that was or may have been stored, and from a failed refresh, until the next refresh works.
2. A field counts as edited as soon as the user enters something, also the same value again.
3. Data up to date: an edited field is sent if it differs from the newest data, not from what the form showed at first.
4. Data old: every edited field is sent.
5. A field that was not edited is never a reason to send something. Values that the API replaces together are still sent together.

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| `states.ts`: `targets-unreachable` | looks for the error inside the form, and also expects "You see old data." | The page now loads again after the lost connection. This fails too, so the error is on the page twice. |
| `quality.spec.ts`: "saving and deleting targets work with the keyboard" | looks for the error inside the form | the same |

No check was removed. All other existing tests, including those that nothing is sent without a change, are as they were.

## Test output

Node 24.24.0. `npm ci` found 0 vulnerabilities, `npm run lint` and `npm run typecheck` report nothing.

```text
npm test         Tests  122 passed (122)
npm run build    ✓ Generating static pages using 6 workers (5/5)
npm run e2e -- --project='chromium-*' --fully-parallel --shard=1/2   161 passed (5.0m)
npm run e2e -- --project='chromium-*' --fully-parallel --shard=2/2   160 passed (4.2m)
npm run e2e -- --project='webkit-*' --fully-parallel --shard=1/2     161 passed (5.7m)
npm run e2e -- --project='webkit-*' --fully-parallel --shard=2/2     160 passed (4.9m)
shellcheck                       exit code 0, no output
deploy/tests/compare-compose.sh  exit code 0, "app and db have only the intended differences"
actionlint                       exit code 0, no output
```

The four parts ran at the same time on their own stacks, with `--fully-parallel`. Together they are the whole suite. The first complete run had 6 failures, all of them the keyboard test in the table above, once per browser and size. After its change, everything was run again.

**20 times in a row**, the 9 new tests and the 2 states at 375 × 667, in two parts per browser:

```text
chromium  110 passed (2.8m)   110 passed (2.8m)
webkit    110 passed (3.2m)   110 passed (3.2m)
```

**The new tests with the code of `main`**, at 375 × 667. The result was the same in Chromium and WebKit: 8 failed, 1 passed.

| Case | Test | `main` |
|---|---|---|
| A | "a first value is sent again after a change without an answer" | fails |
| A | "a first value is sent again also if the targets cannot be loaded" | fails |
| A, empty fields | "emptied fields remove targets saved without an answer", loaded again and not loaded again | both fail |
| B | "after a deletion without an answer, closing the dialog loads the list" | fails: the list still has 2 items |
| C | "a first value is sent again if the refresh after a change failed" | fails |
| C | "a dialog with an old value compares with the new data behind it" | fails |
| Session | "a session that ended with a lost answer causes a single 401" | fails: the page does not load again, so no login appears |
| Entry deletion | "after a deletion without an answer, closing the dialog loads the day" | passes. This already worked and is now protected. |

The tests for A stop with `main` before the wrong claim, because the page does not load again. A temporary test showed the claim itself: the form said "Nothing was changed.", and the server had 160.

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | tests for A, B and C, see the table above |
| 2 | pass | "emptied fields remove targets …", once with a working and once with a failing refresh |
| 3 | pass | "… also if the targets cannot be loaded" for targets, "… if the refresh after a change failed" for entries, and the second half of the test for B |
| 4 | pass | the existing tests are unchanged: "without a change nothing is sent" and "a double click, a repeated Enter or no change" |
| 5 | pass | the input is checked after the page has loaded again. Double click and repeated Enter are in the tests for A and C. Single 401: one test for targets, one for entries. |
| 6 | pass | see "Changed existing tests" |
| 7 | pass | see "Test output" |
| 8 | pass | one stack from each file. `docker inspect`: `{"Type":"local","Config":{"max-size":"5m"}}` for `app` and `db`. Both log commands printed the 58 lines of `app`. |
| 9 | pass | both pass. In a copy outside of the repository, an unquoted `$1` in `send-image.sh` ended `shellcheck` with 1 (SC2086), and `max-size: 9m` in one Compose file ended `compare-compose.sh` with 1. |
| 10 | pass | each browser: **321** tests without `--shard`, **161** in part 1, **160** in part 2. The lists were compared: the same tests, none twice. |
| 11 | pass | `rhysd/actionlint` 1.7.12 reports nothing |

## Deviations

1. **Data also counts as old between a successful change and the refresh after it.** The architecture names only unclear changes and failed refreshes. Otherwise, case C would remain while that refresh is still running.
2. **With an open dialog, the page loads again when the dialog closes,** which the architecture allows. Without a dialog, it does so at once.
3. **One new text:** "You have not edited anything, so nothing was sent." It appears if the user saves old targets without editing them. "Nothing was changed." is not allowed there, and sending would replace newer targets with old ones.
4. **If an entry changes elsewhere while its dialog is open,** fields that were not edited follow the newest data and not the text in the dialog. This matters for estimates, whose five values are sent together.
5. **The message about saved targets is removed when a later attempt fails.** Before, it was only hidden and could come back. "Your change was saved" also no longer appears after a later attempt without an answer.
6. **After a deletion of upcoming targets without an answer, the heading gets the focus,** because the button may disappear.
7. **`shellcheck` runs in CI from its image, pinned by digest** (0.12.0), and not from the runner, so that its version does not change unnoticed. No new action was needed.
8. **CI uses `--fully-parallel` with `--shard`.** Without it, Playwright divides whole files, and the parts have very different sizes. There is still one worker per part.

## Open problems

- **CI has not run,** because nothing was pushed. The job `scripts` ran only step by step on macOS, so `compare-compose.sh` was not tried with the Compose version of the runner.
- **After a lost answer and a successful refresh, saving the same values again says "Nothing was changed."** This is true, because the page then shows the stored values, but it can surprise next to the earlier error.
- **A very slow server can store a change after the refresh has already read the old values.** The data then counts as up to date although it is not. The rule in the architecture does not cover this.
- **For targets, the fields that were not edited keep the values from the first input,** also if another client changes them in the meantime. Saving replaces all four. This was already the case.
