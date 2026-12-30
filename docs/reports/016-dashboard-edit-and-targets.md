# Report 016: Edit entries and targets in the dashboard

All 17 acceptance criteria pass locally. CI has not run, because nothing was pushed.

## Changes

**Backend** (`backend/src/main/java/sammich/auth/`)

| File | Content |
|---|---|
| `RequestCredentials.java` | remembers in the request that its cookie was checked and is not a valid session |
| `SecurityErrors.java` | the only place that sends a 401 or 429 from a filter or the firewall. It removes the cookie of such a request. |

**Dashboard** (`dashboard/src/`)

| File | Content |
|---|---|
| `lib/api.ts` | requests for entries and targets, errors `invalid` (with fields) and `notFound` |
| `lib/useLoad.ts` | loading, refreshing and changing the data of any page. `useToday.ts` adds only the end of the day. |
| `lib/form.ts`, `entryForm.ts`, `targetsForm.ts` | reading numbers, errors by field, and what has to be sent |
| `lib/useSubmit.ts` | state of a form that is being sent: one request at a time, errors, focus |
| `components/Screen.tsx` | frame of both pages: heading, links, messages, "Try again" |
| `components/Dialog.tsx`, `Field.tsx` | dialog, question before deleting, labelled fields with errors |
| `components/EntryDialog.tsx` | editing and deleting an entry |
| `components/TargetsPage.tsx`, `TargetsForm.tsx`, `app/targets/page.tsx` | the page `/targets` |
| `components/Dashboard.tsx` | the login for both pages |

**Tests:** `SessionCookieRemovalTests.java`, `e2e/entries.spec.ts`, `e2e/targets.spec.ts`, `e2e/accessibility.ts` (moved out of `quality.spec.ts`), 28 new states in `e2e/states.ts`, and unit tests next to the new files in `lib/`.

`README.md` and `dashboard/.gitignore`: screenshots go to `dashboard/screenshots/`.

## Patterns

1. A page is `src/app/NAME/page.tsx` with `<Dashboard page="NAME" />`, and an entry in `PAGES` of `Dashboard.tsx`. Its component uses `Screen`.
2. Load data with `useLoad`. Its function and `isOver` must stay the same between renders.
3. Send every change through `change` of `useLoad`. It stops other requests first and loads again afterwards.
4. Forms use `useSubmit` with `Field`, `NumberField` and `FormErrors`. A field has the name the server uses in its errors.
5. Read numbers only with `parseNumber`, and fill fields with `formatForInput`. Limits stay in the server.
6. Keep what was typed apart from the loaded data, so that a refresh cannot change it.
7. Render a `Dialog` next to the data and not inside of it, and close it with `close()` of its ref.
8. Before opening a dialog, focus the button that was clicked, because Safari does not.
9. Ask with `Question` before something that cannot be undone. If a control disappears, give the focus to a heading.
10. Forms have `method="post"` and `autoComplete="off"`, so that values get neither into the address nor into the browser's history.

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| `CredentialTests`: `sessionEndsAfter180Days`, `malformedCookieIsInvalid`, `sessionWorksOnlyAsCookieAndTokensOnlyAsHeader`, `missingHeaderDoesNotHideInvalidCookie` | requests with an invalid session cookie now expect its removal | new contract |
| `LoginTests.logoutEndsSessionAndRemovesCookie` | the same for the ended session | new contract |
| `TokenRestTests.sessionCanBeRevokedThroughList` | the same for the revoked session | new contract |
| `RateLimitTests`: `blocksAfterTenFailuresUntil15MinutesAfterFirst`, `passwordsAndTokensShareCounter` | the same for the kind `session`. The other kinds still check that no cookie is set. | new contract |
| `AuthLogHygieneTests`: `failuresLeaveNoSecretsInLog`, `rejectedRequestsLeaveNothingButAddressInLog` | the same for the requests with a session cookie | new contract |
| `quality.spec.ts`: "everything works with the keyboard" | waits for "As of" before the first Tab. New order: Targets, Log out, Set targets, Edit, Refresh. | named in the task |
| `quality.spec.ts`: "accessibility of …" | moved to `accessibility.ts`. Also checks `select`. With an open dialog, only its controls are clicked, because it blocks the rest. Controls of a hidden form are left out of the size check. | dialogs and selects are new |
| `quality.spec.ts`: "no violation of the policy …" | also opens a dialog, saves, and uses `/targets` | criterion 15 |
| `quality.spec.ts`: "scripts … below 200 KB" | runs for both pages | criterion 15 |
| `screenshots.spec.ts` | other folder. With an open dialog, the picture shows the window and not the whole page. | named in the task, dialogs are new |

The empty cookie in `malformedCookieIsInvalid` moved to the cases that remove nothing, see deviation 1. No check was removed. `useToday.test.ts`, `api.test.ts` and `format.test.ts` only got new tests.

## Test output

Final code, Node 24.24.0. `npm ci` found 0 vulnerabilities, `npm run lint` and `npm run typecheck` print nothing.

```text
npm test                                          Tests  112 passed (112)
npm run build                                     ✓ Generating static pages using 6 workers (5/5)
npm run e2e -- --project='chromium-*' --shard=1/2  146 passed (4.3m)
npm run e2e -- --project='chromium-*' --shard=2/2  145 passed (4.0m)
npm run e2e -- --project='webkit-*' --shard=1/2    146 passed (5.0m)
npm run e2e -- --project='webkit-*' --shard=2/2    145 passed (4.8m)
npm run screenshots                               43 passed (35.4s)
./mvnw -B verify                                  Tests run: 1099, Failures: 0, Errors: 0, Skipped: 0
                                                  BUILD SUCCESS
```

The four parts of `npm run e2e` ran at the same time on their own stacks, with `--fully-parallel` so that they have the same size. Together they are the whole suite: 97 tests at three sizes in two browsers.

**20 times in a row** (criterion 17), 56 tests at 375 × 667, in four parts at the same time:

```text
first run    chromium 1120 passed    webkit 1119 passed, 1 failed
after a fix  chromium  560 passed    webkit  560 passed             only the 28 tests of the targets page
```

The failure was a real error: a repeated Enter could send the targets twice if it came between the answer and the next render. It is fixed, and a unit test covers that moment. It failed before the fix. The tests of the entries were not repeated again, because the fix changed only `TargetsForm.tsx`.

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | see "Test output" |
| 2 | pass | see "Changed existing tests" |
| 3 | pass | `SessionCookieRemovalTests`. Both 401 and 429, each also for a path with `//`. The attributes are compared with the same method as those of the logout. |
| 4 | pass | `login.spec.ts`: "an ended session is sent only once …". It opens `/` and `/targets` by turns and reads the cookie of each request. |
| 5 | pass | `entries.spec.ts`. After each change, the text of every entry is compared with the API. |
| 6 | pass | "a new amount sends only the amount" reads `eaten_at` with microseconds from the database. "a new time sends only the time …" reads the four values. |
| 7 | pass | "times are those of the server", on a device in New York |
| 8 | pass | `form.test.ts`, and "refused values …" for both pages |
| 9 | pass | `useToday.test.ts`, "change": the earlier answer arrives after the new one, and while the change is running |
| 10 | pass | "nothing in the background closes the dialog …" and "a refresh in the background closes no dialog" |
| 11 | pass | `entries.spec.ts` and `targets.spec.ts`. The error 500 is real, caused by a renamed table. |
| 12 | pass | tests with a double click and a repeated Enter, for saving and deleting on both pages, and `TargetsForm.test.tsx` |
| 13 | pass | `targets.spec.ts` |
| 14 | pass | 28 new states. Three keyboard tests, two of them new. The hint about the timezone is no state, but gets the same checks in the test for New York. |
| 15 | pass | "no violation of the policy …". **Today screen and targets page: 146,942 bytes each**, the same 6 files, because both share one bundle. Before, the today screen had 141,355. |
| 16 | pass | `git status` was clean apart from this report, which was not committed yet |
| 17 | pass after a fix | see "Test output" |

All new states were looked at in both modes, in Chromium. The dialogs and forms were also looked at in WebKit.

## Not tested on real devices

Everything ran in Playwright's browsers on macOS. This does not show:

- the on-screen keyboard over a dialog: whether the field and "Save" stay visible, and which decimal separator the keyboard offers
- the date and time pickers of iOS and Android. The tests set the values directly.
- the back button of Android, which should close the dialog like Escape
- whether iOS scrolls the page behind a dialog
- screen readers: how messages, errors and the question before deleting sound
- an empty date field on the iPhone. The desktop version of WebKit shows today's date in grey, which can look like a value. Saving then asks for a date.

## Deviations

1. **An empty session cookie is not removed.** The contract says "not a valid session", but also counts an empty cookie as no credential. Browsers never get one from Sammich, so the existing check stayed.
2. **A failed login does not remove the cookie.** The login never checks it, and it could be a valid session from another tab.
3. **What may have been stored without an answer is sent again.** After a lost connection or an error 500, nobody knows whether a change was stored. The form then sends these fields again even if the user restores the first value, and closing the dialog loads the day again.
4. **Signs are refused in forms**, also `-5`, instead of leaving them to the server.
5. **Saving unchanged targets from today on sends nothing** and says "Nothing was changed". This also covers four empty fields when there are no targets, so nothing is asked then.
6. **After a failed refresh, the form for targets keeps what was saved.** The old targets would look as if nothing had been saved.
7. **The message about saved targets disappears when the next attempt fails**, because next to an error it would look as if the new values had been saved.
8. **`/targets` also refreshes when the user returns to the tab**, at most every 30 seconds like the today screen. What was typed stays. It does not refresh at midnight while it stays open.
9. **`/targets` has no "Log out"**, only the link to the today screen.

## Open problems

- **CI has not run.** The keyboard tests use the key combination of macOS in WebKit, and Linux handles it differently. They are the most likely to need a change.
- **CI may need more time.** The job `e2e` runs one browser in a single part with a limit of 30 minutes. Here, one browser took about 10 minutes of test time.
- **`docs/STATUS.md`, `docs/HANDOVER.md` and `docs/INDEX.md` need an update**, which the task does not allow. `HANDOVER.md` still says that `npm run screenshots` overwrites the pictures of report 014.
