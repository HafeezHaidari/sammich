# Task 024: Log repeated meals from the phone without an AI app

You are a worker on Sammich, a self-hosted nutrition tracker. This task adds what a user needs to log a repeated meal with a few taps: a guide for Shortcuts on the iPhone, and a guide with scripts for the app HTTP Shortcuts on Android.

## 1. Goal and context

Asking an AI app for the same breakfast every day is slow. Both phones can call the REST API directly. The endpoints and the kind of token `SHORTCUT` exist since tasks 006 and 008, but nothing explains them to a user.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Log request", "Log response", "Product", "REST API" with "Authentication" and "Products", "Protection against abuse", "Input", "Errors"
3. `docs/guides/ios-widget.md` for the style of a guide, and `clients/ios-widget/` for a client with tests that run without a phone
4. The official documentation, not your memory: [Shortcuts for iPhone](https://support.apple.com/guide/shortcuts/welcome/ios), above all "Request your first API", and [HTTP Shortcuts](https://http-shortcuts.rmy.ch/documentation) with "Variables", "Scripting" and "Import / Export"

## 2. Scope

You may create or change only:

- `docs/guides/quick-logging.md`
- `clients/android-http-shortcuts/**`: the scripts and their tests
- `clients/ios-shortcuts/**`: only the tests of the requests, if they do not fit elsewhere
- `.github/workflows/ci.yml`: only to run the new tests, in the existing job `widget`
- `README.md`: one line that links the guide
- `docs/reports/024-quick-logging.md`

**What the user gets, on both phones:**

1. **Log a product:** shows the recently logged products, asks for the amount with the last one as suggestion, logs it, and shows what is left today.
2. **Log a fixed meal:** one tap logs the same products with the same amounts, and shows what is left today. The guide says how to get the ID of a product without a computer.

On Android also **3. What is left today**, because there is no widget for it.

**The guide** is for somebody who has never built a shortcut. For the iPhone, it lists every action in its order, with the exact name in the app and every value. For Android, it says where each script is pasted. Both say how to put the shortcuts on the Home Screen.

## 3. Contracts

`docs/ARCHITECTURE.md` is binding. No endpoint changes. In particular:

- **The token** has the kind `SHORTCUT`, one per phone. It is only in the header `Authorization`, never in an address. The guide says where it is stored, who can read it there, that a shared or exported shortcut can contain it, how to prevent that, and how to revoke it.
- **Numbers are JSON numbers.** Text such as `"250"` is refused. An amount typed with a decimal comma must arrive correctly or be refused with a clear message, never become another amount.
- **`idempotencyKey`** is new for every tap and has 8 to 100 characters. A request that is repeated because its answer was lost uses the same key.
- **`possibleDuplicateOf`** is shown to the user, because the meal was stored anyway.
- **No answer:** the user learns that the meal may have been stored, and looks at the dashboard before tapping again.
- **After a 401 or 403,** the shortcut says that the token does not work and sends nothing more in this run. Nothing ever repeats a request by itself, because failures block the login.
- **All values come from the server.** The phone calculates nothing. A negative `remaining` is shown as "over", a missing target as consumed.

## 4. Non-goals

- No change in `backend/`, `dashboard/`, `deploy/` or the widget. No new endpoint and no new dependency.
- No file that has to be signed, uploaded or imported from another website, and no iCloud link
- No estimates, no new products, and no editing or deleting. The dashboard and the AI app do that.
- No native app, no automation by time or place, no Siri phrases beyond the name of the shortcut
- Never open, create or change anything in the app Shortcuts on this computer. It belongs to the user and syncs with their devices.
- Never use the user's installation or the connector "Sammich".

## 5. Acceptance criteria

1. Every request in the guide and in the scripts was sent to a throwaway stack with a token of the kind `SHORTCUT`, and answered as the guide says. The report has the list with the status codes.
2. The Android scripts are tested with `node --test`, against an imitation of the functions of the app that they use. Each function is linked to its documentation. The tests cover: a normal run, no products, cancelling every dialog, amounts such as `250`, `1,5`, `1.5`, `1.234,5`, empty, zero and text, a product measured in ml, no targets, over a target, a possible duplicate, 400, 401, 403, 429 with `Retry-After`, 500, an answer that is not JSON, and no answer.
3. A cancelled dialog sends nothing.
4. Tests show that one tap sends at most one `POST`, with a new key each time.
5. No script writes the token or a meal to a log, a message or an address. A test shows it.
6. The JSON of the iPhone guide is built with the same types that the actions create, sent to the stack, and accepted. A number sent as text is refused, and the guide warns of it at the right step.
7. The guide says for every error what the user sees and does. It does not claim that something was tried on a phone if it was not.
8. Names of actions, menus and functions come from official pages. The guide names the versions they belong to. Whatever no official page confirms is listed in the report under "Not confirmed".
9. The report has a checklist for a real iPhone and a real Android phone, at most 15 steps each, that a user can follow without help.
10. The guide has no real address, token or meal. Links and anchors work.
11. CI runs the new tests. `actionlint` or the parser of GitHub accepts the changed file.

**Hints**

- `GET /products` without `query` lists recently logged products first, with `lastAmount` in g or ml. A new installation has none.
- A list of names needs a way back to the ID, also if two products have the same name and different brands.
- Phones set to German or French type decimals with a comma.
- An iOS Simulator may be on this computer. It may be used for the app Shortcuts if that works without an Apple account. Do not sign in anywhere.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/024-quick-logging -b task/024-quick-logging main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

For the throwaway stack, use a fresh clone with its own `.env`, another `SAMMICH_HTTP_PORT` and `docker compose -p sammich-check024`. Create the token with `scripts/create-token.sh SHORTCUT "Example phone"`. Remove containers, volume, image and clone afterwards, and never touch anything that you did not start.

Before finishing, run all tests in `clients/`. Commit all your work on your branch, including the report. Do not merge or push. Never print passwords or tokens. Keep the worktree.

## 7. Report

Write `docs/reports/024-quick-logging.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each
2. **Requests:** each with the status it got
3. **Test output:** the final lines
4. **Acceptance criteria:** each number with pass or fail and how you checked it
5. **Checklists** for both phones
6. **Not tested** and **Not confirmed**
7. **For the architecture document:** what the overseer should add
8. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `024 done` or `024 blocked: <reason>`.
