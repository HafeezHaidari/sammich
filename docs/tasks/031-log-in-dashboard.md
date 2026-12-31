# Task 031: Log repeated meals in the dashboard

**Recommended:** Sonnet, effort medium, in a fresh session.

## 1. Goal

Building the shortcuts for quick logging takes about 30 minutes per phone. The dashboard can do the same without any setup: open the app, "Log a product", one tap. The server already offers everything for it.

## 2. Read

| What | Why |
|---|---|
| `docs/ARCHITECTURE.md`: "Logging in the dashboard" (**the contract, binding**), "Log request", "Log response", "Products" under "REST API", "Changes without a clear answer", "Rules for its code" | |
| `dashboard/src/lib/api.ts`, `useLoad.ts`, `useSubmit.ts`, `form.ts`, `entryForm.ts`, `format.ts` | requests, forms and numbers |
| `dashboard/src/components/`: `Dashboard`, `Screen`, `Today`, `DayScreen`, `EntryDialog`, `Dialog`, `Field`, `Entries` with its CSS | patterns for pages, dialogs and lists |
| `dashboard/src/app/history/page.tsx`, `dashboard/public/manifest.json` | a new page, and the manifest |
| `dashboard/e2e/`: `states.ts`, `fixtures.ts`, `entries.spec.ts`, and the list of files in `offline.spec.ts` | patterns for tests |
| `docs/guides/quick-logging.md`, lines 1 to 30 | gets a short part at the top |

## 3. Scope

Change only:

- `dashboard/**`
- `backend/src/test/java/sammich/dashboard/DashboardInstallationTests.java`, only if it compares the manifest. Another worker changes everything else in `backend/` at the same time.
- `docs/guides/quick-logging.md`: at most 10 lines at the top, that the dashboard is the quickest way and needs no setup, and when the shortcuts are still better. Tests in `clients/` read this file, so run them.
- the report

Build the page `/add`, the button on the today screen, "Log again" in the dialog of an entry, and the shortcut in the manifest, as in the contract.

**Not part of it:** a new or changed endpoint, creating or editing products, estimates typed by hand, favourites or meals of several products, a fifth link in the navigation, queueing without a connection, the design, new dependencies.

## 4. Rules that matter here

- The dashboard calculates nothing. Values and remaining amounts come from the answer.
- Names of products are data from others: only as text, and long names must not break the layout.
- WCAG 2.2 AA, targets of at least 44 px, light and dark mode, sizes in `rem`, no inline styles. A `<dialog>` is never a grid itself.
- Nothing is written to the browser's storage.
- Only invented data in tests.

## 5. Acceptance criteria

1. With a product that was logged before, it takes two taps from the today screen to log it again with the last amount. The today screen then shows it.
2. A double tap, a repeated Enter, and trying again after a lost answer store **one** meal. End-to-end tests prove each against the real server, with an answer that is lost after the server has stored the meal.
3. "Undo" removes exactly this entry, also after another one was logged. If it is already gone, the page says so.
4. Another amount in g, ml or servings works, with comma and point. Errors of the server are next to the field, and the input stays.
5. While typing, only the last search counts, also if an older answer arrives later. An empty search shows the last products again.
6. "Log again" works for products and estimates, from today and from an earlier day, and always logs for now. The page says so.
7. No products, no result, 401, 403, 429, 500, no connection, and a page from before midnight have a clear state. The new states are in `states.ts` with accessibility checks at all sizes.
8. After "Log a product", going back shows current values.
9. The button, the page and the dialog work with the keyboard alone, and the focus never gets lost.
10. The page opens without a connection and says that Sammich cannot be reached.
11. Lint, types, unit tests, build and all end-to-end tests pass in both browsers. Of the existing tests, only the list of stored files changes.

## 6. Commands

```bash
git worktree add .claude/worktrees/031-log-in-dashboard -b task/031-log-in-dashboard main
```

The dashboard needs Node 24. Check `node -v`, and if it is older:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

While you work, run only the affected files, for example `npm run e2e -- --reporter=dot --project=chromium-small add.spec.ts` (see `playwright.config.ts` for the names). At the end all once: with different numbers in `E2E_STACK`, up to three parts run at the same time, with `--fully-parallel` and `--shard=1/3` to `3/3` per browser. Another worker uses Docker too, so not more than three. Never use a real installation or the connector "Sammich".

## 7. Report

`docs/reports/031-log-in-dashboard.md`, at most 30 lines: result, each criterion with pass or fail, test numbers, deviations, open problems. At most three pictures in `docs/reports/031/`, together below 500 KB.

After two failed attempts at the same problem, stop, commit what works and report it. End your reply with one line: `031 done` or `031 blocked: <reason>`.
