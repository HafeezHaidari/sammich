# Task 023: Page for agreeing to an AI app, and a neutral name for its tokens

You are a worker on Sammich, a self-hosted nutrition tracker. This task adds the page on which the owner allows or refuses an AI app, and renames the kind of token that is still called `CLAUDE`.

## 1. Goal and context

Since task 021, any AI app can connect with OAuth, but the last step is missing: the app sends the owner to `/connect`, which does not exist. After this task, connecting ChatGPT, Gemini, Mistral or Claude needs nothing but the address of Sammich.

Sammich must work with any AI model. So the kind `CLAUDE` becomes `ASSISTANT`, and the dashboard says "AI app".

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard" with "Page for agreeing" (the contract of this task), "Tokens page", "Changes without a clear answer" and "Rules for its code"; "Authentication"; "Connecting AI apps"
3. `docs/reports/021-any-ai-app.md`: "For the page `/connect`" with the answers of the API
4. `docs/reports/020-new-design.md` for the design, and `docs/reports/019-dashboard-tokens.md` for the patterns of a page
5. `dashboard/src/`, above all `Dashboard.tsx`, `Login.tsx`, `Screen.tsx`, `TokensPage.tsx`, `useLoad.ts`, `useSubmit.ts`, and `dashboard/e2e/`

## 2. Scope

You may create or change only:

- `dashboard/**`
- `backend/src/main/resources/db/migration/V3__rename_claude_to_assistant.sql`
- `backend/src/main/java/sammich/auth/` and `backend/src/test/**`: only for the new name
- `scripts/create-token.sh`, `scripts/load-test.py`, `deploy/create-token.sh`, `deploy/sammich.sh`: only for the new name
- `README.md`, `docs/guides/connect-ai-apps.md`, `docs/guides/self-hosting.md`
- `docs/reports/023-connect-page.md`, and pictures in `docs/reports/023/` if they help

**Commit both parts separately,** the name first.

**Part 1: `CLAUDE` becomes `ASSISTANT`**

- `V3` replaces the constraint `access_token_kind_valid` and renames the kind of every existing token, also of revoked ones. **Existing tokens keep working** and keep their label. `V1` and `V2` are merged and must not change.
- API, scripts and `sammich.sh help` know only the new name. `CLAUDE` is refused like any unknown kind. No alias.
- The dashboard calls the kind "AI app", and its texts say "your AI app" where they name Claude but mean any app. Names of real apps in the guides stay.

**Part 2: the page `/connect`**, as described under "Page for agreeing"

- The design is that of the login: the brand, one card, and no navigation. Both buttons are clearly different, and "Refuse" is as easy to find as "Allow".
- The login on this page says why it appears: an app asks for access.
- `docs/guides/connect-ai-apps.md`: everything that says OAuth is not usable yet, or comes later, becomes true. It keeps saying which apps nobody has tested. The table of errors loses "Not found instead of a page" and gets what the new page can say.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. The endpoints do not change, apart from the name of the kind. The overseer changes the name in that document.
- `CLAUDE.md`, all rules. The ID of a request, `redirectTo` and the code in it get into no log, console, storage or picture.

## 4. Non-goals

- No other change in the backend. `/oauth/authorize` keeps its errors as JSON.
- No list of connected apps, no choice of permissions, no "remember this app", no shorter or longer access
- No change in `clients/`, no history, manifest, service worker or offline changes
- No new dependency
- Do not connect a real AI app, and never use the user's installation.

## 5. Acceptance criteria

**Name**

1. `./mvnw verify` passes. A test migrates a database of version 2 with a valid, a revoked and an expired token of the kind `CLAUDE`, and tokens of the other kinds, to version 3. Afterwards the three have the kind `ASSISTANT`, and nothing else in any table has changed.
2. A token that was created before the migration works with `/mcp` after it. Show this once with a throwaway stack: create a token with the code of `main`, then start your version on the same volume.
3. `POST /tokens` and both scripts refuse `CLAUDE` and accept `ASSISTANT`. `git grep -w CLAUDE` finds only `CLAUDE.md`, merged migrations, the test and `V3` of criterion 1, and documents that you may not change. The report has the list.
4. `deploy/tests/compare-compose.sh` passes, and `shellcheck` for all scripts (`HANDOVER.md`, "Commands").

**Page**

5. `npm ci`, lint, type check, unit tests, build and all end-to-end tests pass in Chromium and WebKit at all three sizes.
6. **The whole way, end to end against the real stack:** an app registers, the browser opens `/oauth/authorize`, the owner logs in, sees the host and the name, and allows it. The app gets a code at its address with the right `state` and `iss`, exchanges it, and calls `/mcp`. The token is on the Tokens page with name and host. With an existing session, the same works without a login.
7. Refusing sends `error=access_denied` to the app, and no token exists afterwards.
8. The contract's cases for a request that cannot be decided: missing, repeated, empty and malformed ID, `../tokens/<id>` and its encoded forms (nothing is sent for any of these), unknown, expired and already decided ones, and an ID that expires while the page is open. All show the same text without a button to try again.
9. After the login, Enter pressed again or a double click on "Log in" decides nothing. A double click on "Allow" sends one decision.
10. The answer to the decision gets lost although it was stored: nothing is sent again, and the text of the contract appears. A 401 when deciding leads to the login and then back to the undecided request. A 429, a 500 and no connection are explained, when loading too.
11. Going back in the browser after the decision, also from the cache for pages, never offers the decision again.
12. A test searches the browser's storage of all kinds, the console, the text of the page and the history state for the code and `redirectTo`. They are in none of them. The address of the page is no longer in the history after leaving.
13. Names with HTML, from right to left, with 100 characters without a space, and no name at all; hosts with 253 characters and with `xn--`: all are shown as text, the host stays complete and readable, and nothing breaks the layout at 375 px and with 200% text. A name such as `claude.ai` cannot be mistaken for the host.
14. The warning for `thisDevice` is there exactly if it is true.
15. Every new state is in `e2e/states.ts` and passes the existing checks. The keyboard test covers login, refusing and allowing. The test for the Content Security Policy, the console and foreign origins covers the page. JavaScript of each page stays below 200 KB compressed, and the report names the size.
16. Existing tests change only for the new name, the new texts, the settings of the test stack and the list of states. The report lists each with the reason. No test is weakened.
17. All new end-to-end tests pass 20 times in a row in both browsers at 375 × 667.

**Hints**

- The stack of the end-to-end tests has no `SAMMICH_PUBLIC_URL`, so OAuth is off there. `e2e/stack.ts` has to set it to the address of the proxy.
- `fixtures.ts` empties `access_token` before each test, but not the three tables of OAuth.
- One address can register 10 apps in an hour. Each test has an address of its own, but the fixture `api` does not send it.
- The app of the test needs no server: its address can be answered with `page.route`.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/023-connect-page -b task/023-connect-page main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

Docker must run. The end-to-end tests start their own stack and remove it. Runs with different numbers in `E2E_STACK` can work at the same time, up to four with `--fully-parallel --shard=1/2` and `2/2` per browser. The complete suite then takes 7 to 9 minutes.

Before finishing, run `./mvnw verify` in `backend/`, and in `dashboard/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npm run e2e`, `npm run screenshots`. Look at the screenshots of all new states yourself, in both modes, and fix what looks wrong.

Commit all your work on your branch, including the report. Do not merge or push. Never print passwords, tokens or codes, also not in failure messages of tests. Remove every container, volume and image you created, and never touch one that you did not start. Keep the worktree.

## 7. Report

Write `docs/reports/023-connect-page.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each, for both parts
2. **Texts of the page:** each state with its complete text
3. **Changed existing tests:** each with its reason
4. **Test output:** the final lines of all checks
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Not tested:** real apps and real devices
7. **For the architecture document:** what the overseer should add or correct
8. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `023 done` or `023 blocked: <reason>`.
