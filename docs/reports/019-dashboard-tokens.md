# Report 019: Page for tokens in the dashboard

All 13 acceptance criteria pass locally. CI has not run, because nothing was pushed.

## Changes

**`dashboard/src/`**

| File | Content |
|---|---|
| `app/tokens/page.tsx`, `components/TokensPage.tsx` | the page `/tokens`: list, creating, revoking, and the warning after a missing answer |
| `components/TokenForm.tsx` | form with the kinds, what each may do, and the label |
| `components/NewTokenDialog.tsx` | shows the new token once and copies it |
| `components/Screen.tsx`, `Screen.module.css` | the only place for the links: Today, Targets, Tokens, with the current page marked. "Log out" follows on the today screen. |
| `components/Dialog.tsx` | the text of the button while a request runs can be chosen |
| `lib/api.ts` | requests for tokens |
| `lib/format.ts` | `formatInstant` for times of this device, `quote` for labels inside of sentences |
| `lib/useLoad.ts` | `isUnclear` is exported |

**Tests:** `e2e/tokens.spec.ts` (21 tests), 20 new states in `e2e/states.ts`, one new keyboard test, the size of the new page, and 8 unit tests. In `e2e/fixtures.ts`, `loseAnswer`, `withoutRefresh` and `withServerError` also work for tokens.

**How a token is protected**

- It is only in the state of `TokensPage`, never in an input, because browsers store the text of inputs. The element is excluded from the browser's translation.
- `pagehide` removes it, because browsers can keep a page in memory for going back.
- The result of creating is on the screen and has the focus before the form can be sent again. So a held Enter cannot create a second token, also not after a missing answer.

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| `quality.spec.ts`: "everything works with the keyboard" | the first three Tabs reach Today, Targets and Tokens, before only Targets | links in the header |
| `quality.spec.ts`: "no violation of the policy …" | also creates, copies and revokes a token | criterion 11 |
| `quality.spec.ts`: "scripts … below 200 KB" | also runs for `/tokens` | criterion 11 |

No check was removed. `api.test.ts` and `format.test.ts` only got new tests.

## Test output

Node 24.24.0. `npm ci` found 0 vulnerabilities, `npm run lint` and `npm run typecheck` report nothing.

```text
npm test              Tests  130 passed (130)
npm run build         ✓ Generating static pages using 7 workers (6/6)
npx playwright test --project='chromium-*' --fully-parallel --shard=1/2   225 passed (7.4m)
npx playwright test --project='chromium-*' --fully-parallel --shard=2/2   225 passed (6.8m)
npx playwright test --project='webkit-*' --fully-parallel --shard=1/2     225 passed (8.4m)
npx playwright test --project='webkit-*' --fully-parallel --shard=2/2     225 passed (7.7m)
npm run screenshots   64 passed (46.4s)
```

`npm run e2e` calls the same `playwright test`. The four parts ran at the same time on their own stacks and are the whole suite: 150 tests at three sizes in two browsers.

**20 times in a row** at 375 × 667: all new tests and states and the two extended tests, 45 in total, in two parts per browser:

```text
chromium  450 passed (13.3m)   450 passed (13.2m)
webkit    450 passed (15.5m)   450 passed (15.5m)
```

## Acceptance criteria

| # | Result | How checked |
|---|---|---|
| 1 | pass | see "Test output" |
| 2 | pass | "a token of each kind …" sends the same 7 requests with each kind, including `/mcp`, and compares every status. The list is compared with `GET /tokens`, with all times. |
| 3 | pass | "the token is shown once" and "nothing in the background removes the token". The second one also covers an error 500 and an ended session. Playwright turns off the cache for going back, so "a page that the browser keeps …" sends the page the event of the browser instead. |
| 4 | pass | "the token is nowhere but on the screen": local and session storage, IndexedDB, caches, private files, cookies, address, history state, console, and address, headers and body of all requests |
| 5 | pass | the clipboard is pasted into a field and compared, in both browsers. To test a refusal and a missing clipboard, the test replaces the function of the browser. The page then selects the token, and a single click selects it too. |
| 6 | pass | "a stored token whose answer got lost …", "the warning also comes if the list cannot be loaded", and "an error 500 also …" |
| 7 | pass | "a double click and a repeated Enter …", also without a connection, where the first attempt fails before the second click. Unit tests cover a held Enter between the answer and the next render. |
| 8 | pass | four tests for revoking |
| 9 | pass | "rejected labels …" and "labels in other languages …": Arabic, Chinese, 100 × "W", HTML. The states with these labels also pass at 200% text. |
| 10 | pass | 20 states, and "creating, copying and revoking a token work with the keyboard" |
| 11 | pass | **149,313 bytes on each of the three pages**, the same 6 files, because they share one bundle. In report 016, it was 146,942. |
| 12 | pass | see "Changed existing tests". Two tests were extended for criterion 11, not for the links. |
| 13 | pass | see "Test output" |

All new states and the changed headers were looked at in both modes in Chromium. The headers, the list and the new token were also looked at in WebKit, at 200% text and at 1280 px, in light mode.

## Not tested on real devices

- Safari and Chrome on a phone: copying, selecting the token by touch, and going back to a page that the browser kept
- the back button of Android while the token is shown. The dialog should stay open.
- screen readers

## Deviations

1. **If the session ends while a token is shown, the login appears only after closing the token.** The login would remove a token that can never be shown again. No request is sent in the meantime.
2. **Escape and the back button of Android do not close the new token,** so that it is not lost by accident. "Close" does, and so does leaving the page.
3. **Times are those of the device,** and the page says so. `GET /tokens` contains no timezone, unlike the day.
4. **After an error 500, the form shows only the warning** and not "Try again in a moment", which would contradict it.
5. **The warning stays** until a token is created or the one it names is revoked.
6. **The current page is also a link in the header,** so that the links are the same everywhere. "Log out" is still only on the today screen.
7. **Playwright's browsers were installed in a temporary folder.** The shared folder `~/Library/Caches/ms-playwright` disappeared while tests were running. No command of this task deleted it. The next task has to install them again.

## Open problems

- **CI has not run.**
- **If the session ends together with a lost answer,** the login appears and the warning is gone. The list after the login shows the token as never used.
- **Reloading or leaving the page while a token is being created** can also leave one that nobody has seen. There is no warning then.
- **`docs/STATUS.md`, `docs/HANDOVER.md` and `docs/INDEX.md` need an update,** which the task does not allow.
