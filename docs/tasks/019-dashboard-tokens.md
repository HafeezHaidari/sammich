# Task 019: Page for tokens in the dashboard

You are a worker on Sammich, a self-hosted nutrition tracker. This task adds a page that creates, lists and revokes the tokens of clients.

## 1. Goal and context

The iPhone widget and Shortcuts need a token on the phone. So far, a token can only be created on the server with a script, and must then be brought to the phone. With this page, the owner creates it on the phone and copies it there. After losing a device, its access is revoked in the same place.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard" with "Tokens page" (the contract of this task), "Changes without a clear answer" and "Rules for its code"; "Authentication"; the table of endpoints
3. `docs/reports/016-dashboard-edit-and-targets.md`, "Patterns", and `docs/reports/017-unclear-answers-and-checks.md`, "The rule"
4. `dashboard/src/`, above all `TargetsPage.tsx`, `Dialog.tsx`, `useLoad.ts`, `useSubmit.ts`, and `dashboard/e2e/`

## 2. Scope

You may create or change only:

- `dashboard/**`
- `docs/reports/019-dashboard-tokens.md`

Another worker changes `clients/` and `.github/` at the same time. Do not touch them.

Build the following.

- **New page `/tokens`**, as described under "Tokens page", with the same frame, login and patterns as `/targets`
- **Links:** the today screen and `/targets` get a link to it, and it links to both. With three links and "Log out", the header must still work at 375 px and with 200% text. Solve this in one place for all pages.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. The endpoints do not change.
- `CLAUDE.md`, all rules. Limits of the label come from the server's error messages.

## 4. Non-goals

- No QR code, no sharing of tokens, no expiry dates, no renaming, no tokens for other permissions
- No setup of widgets or Shortcuts, no texts about how they are installed
- No history, manifest, service worker or offline changes
- No new dependency, no change of the backend, no migration

## 5. Acceptance criteria

1. `npm ci`, lint, type check, unit tests, build and all end-to-end tests pass in Chromium and WebKit at all three sizes.
2. End-to-end tests against the real stack create a token of each kind and use it with the API: it can do what its kind allows, and is refused elsewhere. The list then equals `GET /tokens`.
3. The token is shown once. After closing it, after loading the page again, and after going back in the browser, it is nowhere on the page. While it is shown, a refresh, returning to the tab, midnight and a failed request do not remove it.
4. A test creates a token and then searches the browser's storage of all kinds, the address, the history state, the console and all requests after the answer for it. It is in none of them.
5. The button to copy puts exactly the token on the clipboard. If the browser refuses, the token can be selected by hand, and the page says so.
6. After a missing answer to creating, the page loads the list again and gives the warning of the contract. Nothing is sent again without the user. A test with a real, stored token whose answer gets lost covers this, also if loading the list fails too.
7. A double click or a repeated Enter creates one token and revokes one token.
8. Revoking asks first. Afterwards the token gets a 401 from the API. A token that was already revoked elsewhere is explained, and the list is loaded again. Revoking the own session leads to the login, with a single 401.
9. Rejected labels are explained next to the field, and the input stays. Labels in other languages and directions, with 100 characters, and with HTML in them are shown as text and break no layout.
10. Every new state is in `e2e/states.ts` and passes the existing checks. The keyboard test covers creating, copying, closing and revoking, and where the focus is afterwards.
11. The test for the Content Security Policy, the console and foreign origins covers the page. JavaScript of each page stays below 200 KB compressed. The report names the size.
12. Existing tests change only for the links in the header. The report lists each with the reason. No test is weakened.
13. All new tests pass 20 times in a row in both browsers at 375 × 667.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/019-dashboard-tokens -b task/019-dashboard-tokens main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

The end-to-end tests start their own stack and remove it. Runs with different numbers in `E2E_STACK` can work at the same time, up to four with `--fully-parallel --shard=1/2` and `2/2` per browser. The complete suite then takes about 6 minutes. Little disk space is free on this computer, so remove what you built.

Before finishing, run in `dashboard/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npm run e2e`, `npm run screenshots`. Look at the screenshots of all new states and of every changed header yourself, in both modes, and fix what looks wrong.

Commit all your work on your branch, including the report. Do not merge or push. Never print passwords or tokens, also not in failure messages of tests. Remove every container, volume and image you created. Keep the worktree.

## 7. Report

Write `docs/reports/019-dashboard-tokens.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each
2. **Changed existing tests:** each with its reason
3. **Test output:** the final lines of all checks
4. **Acceptance criteria:** each number with pass or fail and how you checked it
5. **Not tested on real devices**
6. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `019 done` or `019 blocked: <reason>`.
