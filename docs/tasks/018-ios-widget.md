# Task 018: iOS widget

You are a worker on Sammich, a self-hosted nutrition tracker. This task adds the widget for the Home Screen and Lock Screen of the iPhone.

## 1. Goal and context

The owner sees at a glance how much is left today, without opening anything. The widget is a script for the free app Scriptable. It displays one answer of the API and calculates nothing.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "iOS widget" (the contract of this task), "Day summary", "Authentication", "Protection against abuse"
3. `docs/DECISIONS.md`: "Test with Claude, widget and tokens"
4. The documentation of Scriptable, <https://scriptable.app/docs/>. Each page also exists as Markdown, for example <https://scriptable.app/docs/reference/listwidget.md>. Do not rely on memory: the old address `docs.scriptable.app` is gone, and `addProgress` is new. You need at least `listwidget`, `widgetstack`, `widgettext`, `config`, `keychain`, `request`, `filemanager`, `alert`, `script`, `color`, `font`.
5. `dashboard/src/components/Nutrients.tsx` and `dashboard/src/app/globals.css`: wording and colours to match

## 2. Scope

You may create or change only:

- `clients/ios-widget/**`
- `docs/guides/ios-widget.md`
- `.github/workflows/ci.yml`, only one new job, and `publish` needs it
- `README.md`, only one sentence with a link to the guide
- `docs/reports/018-ios-widget.md`

Another worker changes `dashboard/` at the same time. Do not touch it.

Build the following.

- **`clients/ios-widget/Sammich.js`**, one file that is pasted into Scriptable, as described under "iOS widget"
- **Tests** in `clients/ios-widget/tests/`, with `node --test` of Node 24 and invented replacements for the globals of Scriptable. They load the real script unchanged, so nothing in it exists only for tests.
- **CI:** a job that runs them
- **Guide** for users: install Scriptable, create a token of the kind `WIDGET`, add the script, set it up, add it to the Home Screen and the Lock Screen, what the states mean, a new token, removal. A token is created with `./sammich.sh token WIDGET "iPhone widget"`, or on the page `/tokens` of the dashboard, which is built at the same time. Say that values on the Lock Screen can be seen by anybody who sees the phone, and that iOS decides when the widget refreshes. Promise no live updates.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. The backend does not change.
- `CLAUDE.md`, all rules. Numbers are displayed as the API sends them, only formatted for the language of the device. Texts are English.
- Pin every action in CI to a commit, like the existing ones.

## 4. Non-goals

- No logging from the widget, no buttons, no Shortcuts, no Android widget
- No list of entries, no history, no charts apart from progress bars and rings
- No update function and no code loaded from the internet
- No dependency, neither in the script nor for the tests

## 5. Acceptance criteria

1. The tests run with `node --test` without installing anything, and pass in the new job of CI.
2. Every row of the table "Requests" has a test, for all five sizes where the display differs. After a 401 and a 403, ten more runs send no request, also after a restart. Entering a new token starts requests again. After a 429, nothing is sent until the time is over, also without a valid `Retry-After`.
3. A request to an address that redirects does not send the token there. A test checks that redirects are stopped.
4. The last answer: shown and marked as old if there is no connection; its values not shown if its `date` is not today in its `timezone`, with a device in another timezone and around midnight; damaged or missing files cause no error.
5. The token appears in no file, message, console output, URL or error text. A test searches everything the script gives to the replacements, for every state.
6. The setup refuses `http://`, a path, a query, a user name in the address, and an empty token, each with a clear message, and accepts spaces around both and a `/` at the end. Nothing is saved unless the answer is 200, and an existing connection stays if a new one fails.
7. Tests cover for each size: all targets, no targets, only some, over the target, 0 consumed, and numbers with five digits. "over" is readable without colours.
8. `refreshAfterDate` is tested before midnight, also on the days when the clocks change.
9. Every property and method of Scriptable that the script uses exists in its documentation. The report lists each with the page. The replacements in the tests fail for everything that does not exist there.
10. The script works against a real server: run it once with `Request` replaced by real requests to a throwaway stack, with a valid and with a revoked token. The report shows the texts of the widget for both. With the revoked one, the log of the server has one failed attempt.
11. The guide can be followed without knowledge of the repository. Each step names the buttons as they are in the documentation of Scriptable or Apple. What you could not check on a device is marked in the report, not in the guide.
12. `actionlint` passes for the workflow.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/018-ios-widget -b task/018-ios-widget main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

A throwaway stack: `docker compose -p sammich-widget up --build -d --wait` in your worktree, with your own `.env` (see `.env.example`), random passwords and another `SAMMICH_HTTP_PORT`. The script accepts only `https://`, so replace the address inside of your `Request`, not in the script. Remove the stack with `docker compose -p sammich-widget down --volumes --rmi local`. Never touch another stack. Little disk space is free on this computer, so remove what you built.

Workflow check: `docker run --rm -v "$PWD:/repo:ro" -w /repo rhysd/actionlint`

Commit all your work on your branch, including the report. Do not merge or push. Never print passwords or tokens. Keep the worktree.

## 7. Report

Write `docs/reports/018-ios-widget.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each
2. **What each size shows,** as text, for a normal day and for each problem
3. **Used functions of Scriptable,** with the page of the documentation
4. **Test output:** the final lines of all checks
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Checklist for the iPhone:** at most ten steps with the expected result, for the test on the real device
7. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `018 done` or `018 blocked: <reason>`.
