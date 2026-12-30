# Report 023: Page for agreeing to an AI app, and a neutral name for its tokens

An AI app can now connect with nothing but the address of Sammich: the owner logs in, sees where the access goes to, and allows or refuses it. The kind `CLAUDE` is `ASSISTANT` everywhere, and existing tokens keep working. No real AI app was connected.

## Changes

**Part 1, the name** (first commit)

| File | Content |
|---|---|
| `backend/…/V3__rename_claude_to_assistant.sql` | replaces the constraint and renames the kind of every token |
| `backend/…/auth/` | `TokenKind`, `Permissions`, `AccessTokenService`: only the name |
| `backend/…/MigrationTests.java` | new test for `V3` |
| `scripts/`, `deploy/` | `create-token.sh` (both), `load-test.py`, `sammich.sh help` |
| `dashboard/src/components/` | the kind is called "AI app". "Ask Claude to suggest some" is now "ask your AI app to suggest some". |
| `README.md`, both guides | the name |

**Part 2, the page** (second commit)

| File | Content |
|---|---|
| `dashboard/src/app/connect/page.tsx` | the page |
| `dashboard/src/components/ConnectPage.tsx`, `.module.css` | all its states, and sending the decision |
| `dashboard/src/lib/connectionRequest.ts` | takes the ID from the address, only if there is exactly one UUID |
| `dashboard/src/lib/api.ts` | `loadConnection`, `decideConnection` |
| `dashboard/src/components/Dashboard.tsx`, `Login.tsx` | the page, and the reason for the login |
| `dashboard/e2e/connect.spec.ts` | 30 new tests |
| `dashboard/e2e/fixtures.ts`, `states.ts`, `stack.ts` | an invented app, 24 new states, and the public address of the test stack |
| `docs/guides/connect-ai-apps.md`, `self-hosting.md`, `README.md` | OAuth is described as usable, with a new section "Allow an app with OAuth" |

## Texts of the page

The brand "Sammich" is above every card.

| State | Text |
|---|---|
| Login | **An app asks for access.** Log in to Sammich to decide about it. Then the usual form, and "Your session has ended. Log in again to continue." if that is the reason. |
| Loading | **Connect an app.** Loading … |
| Question | An app asks for access to your diary. The access goes to **app.example.org** |
| … on this device | **This is a program on this device,** and not a website. Any program here can ask like this. |
| … with a name | The app calls itself **Example App**. This name is not proven. Every app can choose any name. |
| … always | It can read, log, change and delete meals, and change products and targets. · The access is valid for one year. You can revoke it at any time under Tokens. · **Only allow this if you have just started it in the app.** · Buttons "Refuse" and "Allow", then "Refusing …" or "Allowing …" |
| … refused by the server (429, 403) | additionally the usual message, such as "Too many failed attempts from your network. Try again in 15 minutes." |
| Allowed | **You have allowed the access.** Continue in the app. If it is not connected, start again there. |
| Refused | **You have refused the access.** The app gets no access. You can close this page. |
| Missing, invalid, unknown, expired or decided | **There is nothing to decide.** This request does not exist, has expired, or was already decided. Start again in the app. |
| Answer to the decision is missing | **No clear answer came from the server.** The connection to Sammich was lost. Nobody knows whether your decision was stored, and it is not sent again. The app has no access, because it did not get the answer. Start again in the app. |
| Error 500 when deciding | the same, with "The server has a problem." instead of "The connection to Sammich was lost." |
| Error when loading | **Connect an app.** The usual message for 429, 500 or no connection, and the button "Try again" |

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| 14 classes in `backend/src/test` | `CLAUDE` is `ASSISTANT`, also in the names of a method, two variables and a comment | new name |
| `tokens.spec.ts` | the kind and "AI app" | new name |
| `targets.spec.ts` | "ask your AI app to suggest some" | new text |
| `quality.spec.ts`: "no violation of the policy …" | also allows an app. Nothing was removed. | criterion 15 |
| `quality.spec.ts`: size of the scripts, `design.spec.ts`: size of the fonts | one more page in the list | criterion 15 |
| `api.test.ts` | one new test, and its import has several lines | the decision is sent once |
| `stack.ts` | `SAMMICH_PUBLIC_URL` | OAuth is off without it |
| `fixtures.ts` | also empties the three tables of OAuth, and `withServerError` accepts `oauth_request` | settings of the test stack |

## Test output

Node 24.24.0, on macOS with Apple silicon. `./mvnw` ran with `-o`, because all dependencies were there.

```text
./mvnw verify               Tests run: 1373, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS
npm ci                      added 422 packages, found 0 vulnerabilities
npm run lint                no errors, no warnings
npm run typecheck           no errors
npm test                    Test Files 13 passed (13), Tests 234 passed (234)
npm run build               7 of 7 pages, with /connect
npm run screenshots         186 passed (93 states at 375 px and at 1280 px)
compare-compose.sh          only the intended differences, exit 0
shellcheck, all *.sh        no output, exit 0

End-to-end tests, all three sizes, in four parts at once (--fully-parallel --shard)
chromium 1/2                353 passed (9.8m)
chromium 2/2                352 passed (9.8m)
webkit 1/2                  351 passed, 2 skipped (11.4m)
webkit 2/2                  350 passed, 1 skipped, 1 FAILED (11.3m)
webkit 2/2, second run      351 passed, 1 skipped (10.4m)

20 times in a row at 375 x 667: all new tests and states, and the extended test of the policy
chromium                    580 passed, 580 passed
webkit                      580 passed, 580 passed
```

The skipped test is the one for the safe areas, which only Chromium can set. The failure is described under "Open problems".

**Upgrade with a throwaway stack:** a token created with the code of `main`, then this branch on the same volume:

```text
main: /mcp 200                              CLAUDE|Old app
branch: /mcp with the old token 200         ASSISTANT|Old app
scripts/create-token.sh CLAUDE: exit 2      ASSISTANT: exit 0, /mcp 200
deploy/create-token.sh CLAUDE: exit 2       ASSISTANT: exit 0, /mcp 200
POST /tokens CLAUDE: 400, "kind must be ASSISTANT or SHORTCUT or WIDGET"
POST /tokens ASSISTANT: 201
```

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | pass | `MigrationTests.version3RenamesOnlyTheKindOfTokensForAiApps` compares every row of all 8 tables |
| 2 | pass | upgrade above |
| 3 | pass | upgrade above, and the list below |
| 4 | pass | output above |
| 5 | pass, in the second run of one part | output above |
| 6 | pass | "an app connects after a login" and "… with an existing session", both starting on another website |
| 7 | pass | "a refused app gets an error and no access" |
| 8 | pass | "an address without exactly one valid ID sends nothing" (15 addresses), "a request that is unknown …", "a request that ends while the page is open …" |
| 9 | pass | three tests for Enter and double clicks. The two for double clicks, and the one for a window that comes back, fail when the guards are removed. |
| 10 | pass | tests for a lost answer, no connection, 500, 429 and an ended session, when deciding and when loading |
| 11 | pass | "going back never offers …" and "a page that stays or that the browser has kept …", and once with the real cache of Chromium |
| 12 | pass | "the code is nowhere …". The length of the history and going back and forward show that the address is gone. For the ID in the console, see "Open problems". |
| 13 | pass | 8 kinds of names and hosts, at 100% and 200% text. The host always has the largest text. |
| 14 | pass | "only an address of this device causes the warning", 7 addresses |
| 15 | pass | 24 states, the keyboard test, and the test of the policy. **152,957 bytes** of JavaScript, the same 6 files on each page (gzip of the build). The end-to-end test checks what is really sent. |
| 16 | pass | "Changed existing tests" |
| 17 | pass | output above |

All new states were looked at in both modes in Chromium at 375 px, and four of them at 1280 px. Nothing had to be corrected.

**Remaining uses of `CLAUDE`** (`git grep -w CLAUDE`)

- merged migration `V1`, the new `V3`, and `MigrationTests.java`
- `docs/ARCHITECTURE.md` (4 lines), `DECISIONS.md` (2), `HANDOVER.md` (2) and `STATUS.md` (2) with the old name of the kind. I may not change them.
- `docs/INDEX.md` and `OVERSEER.md`: only the file `CLAUDE.md`
- `docs/tasks/` and `docs/reports/`: history, and the file `CLAUDE.md`

## Not tested

- **Real AI apps:** Claude, ChatGPT, Gemini and Mistral. The app in the tests is invented, and its address is answered by the test.
- **Real devices:** Safari on an iPhone, Chrome on Android, password managers, screen readers. Also what a phone does when the address of an app opens the app instead of a website.
- **The cache for pages in Safari.** Playwright turns it off in both browsers, so the tests send the page its events instead. In Chromium, I checked it once with the real cache: the page came back from it with "You have allowed the access" and without a button.

## For the architecture document

- `CLAUDE` becomes `ASSISTANT`, and the note that `/connect` does not exist goes away.
- **Page for agreeing:** both buttons do nothing in the first second after they appear or after the window comes back to the front.
- **Page for agreeing:** an error 500 when deciding counts as a missing answer. After 403 and 429, surely nothing was stored, so the question stays.
- **Rules for its code, 8:** `/connect` uses `Dashboard` for the login, but its own frame with the class `narrow`.

## Deviations

1. **Both buttons wait for one second,** which the contract does not name. The second click of a double click on "Log in" could otherwise hit "Allow", and a stranger's window that closes between two clicks could cause the same. They have `aria-disabled` meanwhile, but look the same.
2. **The host is the main heading,** together with the sentence before it. So it is the largest text, and screen readers read it first after the login.
3. **A failed refresh in the background is not shown** while the question is on the screen. The content of a request never changes, and the decision itself shows every problem.
4. **The states "Allowing …" and "Refusing …" use a blocked address** and hold the request back for 10 seconds. The check of all controls needs buttons that work again afterwards.
5. **The heading of the login is another one on this page,** "An app asks for access" instead of "Welcome back".

## Open problems

- **The browser itself writes the address of a failed request into its console,** for example of the 401 before the login, and this address has the ID. No script can prevent that. The code and `redirectTo` are never in it. The ID alone gives no access, because only the owner can use it.
- **One existing test failed once:** "stopped server, on the login and on the today screen", in WebKit on the desktop. After the restart of the server, the day did not appear within 5 seconds. It then passed 16 of 16 times alone, and in the second run of the same part. I suspect the slow first answers of a restarted server while four stacks were running, but did not prove it. The test was not changed.
- **CI has not run,** because nothing was pushed. The suite has 1410 runs, 342 more than before, so its parts take longer.
