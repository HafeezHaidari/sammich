# Task 020: New design of the dashboard

You are a worker on Sammich, a self-hosted nutrition tracker. This task gives the dashboard a new look. What it does stays the same.

## 1. Goal and context

The owner has designed the dashboard in Google Stitch: light and airy, with rounded cards, blue tones and a ring for the calories. The design covers the login and the today screen, each for phone and desktop. The other pages, the dialogs and all states follow from it.

Read first:

1. `CLAUDE.md`
2. `docs/design/aerocal/`: `DESIGN.md` completely, the four pictures in `screens/`, then the HTML in `components/` and `screens/`. It is a **reference and no source code**: do not copy its Tailwind classes, scripts or links to other servers.
3. `docs/ARCHITECTURE.md`: "Dashboard", above all "Design", "Accessibility" and "Rules for its code"
4. `docs/DECISIONS.md`: "New design"
5. `dashboard/src/`, `dashboard/e2e/`, above all `Screen.tsx`, `Nutrients.tsx`, `globals.css`, `accessibility.ts`, `states.ts`

## 2. Scope

You may create or change only:

- `dashboard/**`
- `clients/ios-widget/Sammich.js`, only the values of its colour constants, and its tests if they check them
- `docs/reports/020-new-design.md`

Build the following.

| Part | Result |
|---|---|
| **Base** | colours of both modes, fonts, radii, spacing, shadows and motion as variables in `globals.css`. No other file contains a colour. |
| **Frame** | bar at the top with the logo in a round badge and the name Sammich, background with the gradient, navigation as described under "Design". "Log out" stays on the today screen, now in the bar. |
| **Today** | date above the heading "Today". Card "Daily stack" with ring, percentage, consumed value and target, and next to the ring the bars for protein, carbs and fat with consumed value, target and remaining value. Then "Today's meals" as cards, two columns on the desktop. The time of the data and "Refresh" stay. |
| **Login** | as in the design, with one field "Owner password", a button to show the password, and the heading "Welcome back". On the phone with `layers.jpg` as the small tile above. From 64 rem on with the second card instead: logo, picture, "Stack your day in clean, balanced layers.", below it "Track your calories, protein, carbs and fat in one calm place.", and the chips Calories, Protein, Carbs and Fat. |
| **Targets, Tokens, dialogs, 404 page** | the same cards, inputs, chips and buttons |
| **All states** | see `states.ts`. Each has to look as if it had been part of the design. |
| **Logo and icon** | `docs/design/aerocal/logo.svg` in the bar and on the login, `icon.svg` instead of the old `dashboard/src/app/icon.svg`. The shapes stay unchanged. Where the logo stands without its badge, it has one colour, as its comment says. The three bars in the pictures are not used. |

**Hints**

- A few places of the design still say "Lumis". That was the earlier name and always means Sammich.
- The kcal of a meal stay on one line next to a long name. In the picture of the phone, they break.
- The ring needs no calculation: `pathLength="100"` and the percentage of the API as `stroke-dasharray`, both as attributes of the SVG, because inline styles are blocked. Above 100 it is full.
- An element with `backdrop-filter` becomes the frame of reference for `position: fixed` inside of it. A navigation at the bottom of the screen must not be inside of such a bar.
- The fonts are on Google Fonts and in the packages of Fontsource. Download the WOFF2 files for Latin and Latin Extended once, add them with the text of their licence, and load Latin Extended only when it is needed. Do not add a package.
- `docs/design/aerocal/layers.jpg` may be converted to a smaller format and copied into `dashboard/`.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. It wins over the design, for example with the remaining value of each macro, which the design does not show.
- **Behaviour stays:** requests, forms, messages, focus, order of the Tab key within the content, and all texts, except for those named here and where the new layout makes them wrong
- `CLAUDE.md`, all rules. The dashboard calculates no value.

## 4. Non-goals

- Nothing from the list of left out things under "Design", also not as a disabled button or a placeholder
- No switch between light and dark, no other themes, no animation that delays a value or an action
- No new page, no new request, no change of the backend, the manifest or a service worker
- No new dependency, no Tailwind, no icon font

## 5. Acceptance criteria

1. `npm ci`, lint, type check, unit tests, build and all end-to-end tests pass in Chromium and WebKit at all three sizes. The tests of the widget pass.
2. **Side by side:** the report contains, for the login and the today screen on phone (390 px) and desktop (1280 px), the picture of the design next to the built screen with similar invented data, and a list of every visible difference with its reason. Store these four comparisons in `docs/reports/020/`, together below 1 MB.
3. Every state in `states.ts` passes the existing checks in both modes: Axe, 200% text, targets of at least 44 px. The contrast of borders of controls, bars, the ring and icons that carry meaning is at least 3:1 against what is next to them, or the same information is there as text. The report names the calculated values.
4. The navigation at the bottom never covers content or the control with the focus: a test goes through the today screen, `/targets` and `/tokens` with the keyboard at 375 × 667, also with 200% text and with 20 entries. It respects the safe areas of the iPhone.
5. Existing tests change only for the named texts, the new structure and the order of links in the frame. The report lists each with its reason. No check is weakened or removed.
6. No request goes to another origin, and the Content Security Policy is unchanged. The existing test covers all pages, with fonts and the picture loaded.
7. The ring and the bars have a name and a value for screen readers. Over a target, no target, 0%, 100% and 250% have tests, and "over" is readable without colours.
8. Long names (200 characters, without spaces, right to left), numbers with five digits, and the languages `en-US`, `de-DE` and `fr-FR` break no layout at 320 px, 375 px and 1280 px.
9. With "reduce motion", nothing moves. Without `backdrop-filter`, everything is readable.
10. JavaScript of each page stays below 200 KB compressed. The fonts that a page in English loads are together below 130 KB, the picture is below 60 KB and is loaded only where it is shown. The text is visible before the fonts have arrived. The report names all sizes.
11. The button for the password shows and hides it, has a name that says what it does, keeps the focus and the text, and the password is hidden again when the form is sent. Password managers still recognise the form: the names and `autocomplete` of the fields stay.
12. No file outside of `globals.css` contains a colour, apart from the logo, `icon.svg` and the widget. The widget has the same values.
13. All new tests, and the keyboard tests, pass 20 times in a row in both browsers at 375 × 667.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/020-new-design -b task/020-new-design main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

The browsers of Playwright may be missing: `npx playwright install chromium webkit`. The end-to-end tests start their own stack and remove it. Runs with different numbers in `E2E_STACK` can work at the same time, up to four with `--fully-parallel --shard=1/2` and `2/2` per browser. Little disk space is free on this computer, so remove what you built.

Before finishing, run in `dashboard/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npm run e2e`, `npm run screenshots`. Look at the screenshots of **all** states yourself, in both modes, at 375 px and 1280 px, and fix what looks wrong. Compare them again with the design at the end.

Commit all your work on your branch, including the report. Do not merge or push. Never print passwords or tokens. Remove every container, volume and image you created. Keep the worktree.

## 7. Report

Write `docs/reports/020-new-design.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each
2. **Comparison with the design:** the four pictures and the list of differences
3. **How to use it:** in at most ten lines, which variables and components later pages need
4. **Changed existing tests:** each with its reason
5. **Test output:** the final lines of all checks, with contrasts and sizes
6. **Acceptance criteria:** each number with pass or fail and how you checked it
7. **Not tested on real devices**
8. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `020 done` or `020 blocked: <reason>`.
