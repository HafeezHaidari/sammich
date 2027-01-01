# Task 032: New look of the dashboard, "Berry & Mint" and "Oat & Matcha"

**Recommended:** Sonnet, effort high, in a fresh session. **Starts only after 031 is merged,** because both change `dashboard/`.

## 1. Goal

The owner has redesigned the dashboard in Google Stitch: dark plum glass with lavender, mint and peach, and a light mode in oat and matcha green. This task brings the look to everything that exists. The new features in the pictures (water, weight, week, nutrition quality, meal types, scan, voice, people) follow in tasks of their own. Leave room for them, but show no placeholder.

## 2. Read

| What | Why |
|---|---|
| `docs/design/aerocal/DESIGN.md`, complete | fonts, sizes, shapes, dark colours. **For the light mode, its last section applies.** |
| `docs/design/aerocal/screens/`: all five pictures, then the HTML of `home-desktop`, `home-desktop-light`, `home-mobile` and `login-mobile` from `<body>` on | glass, glow, sheen and spacing. **Reference and no source code:** no Tailwind, no icon font, nothing from other servers. |
| `docs/ARCHITECTURE.md`: "Design", "Accessibility", "Rules for its code" | binding, and it wins over the pictures |
| `dashboard/src/app/globals.css`, `colors.test.ts` | the only file with colours, and its checks |
| `dashboard/src/components/`: `Screen`, `Brand`, `Nutrients`, `Entries`, `Login`, `DayScreen`, `Dialog`, `Form` with their CSS, and the page `/add` of 031 | what changes |
| `dashboard/e2e/`: `design.spec.ts`, `accessibility.ts`, `states.ts` | checks that stay |
| `docs/reports/020-new-design.md`, only its list of differences from the pictures | reasons that still apply |

## 3. Scope

Change only `dashboard/**`, the colour constants in `clients/ios-widget/Sammich.js` with their tests, `docs/design/aerocal/icon.svg` and `logo.svg` (only colours), the three pictures in `docs/images/`, and the report.

1. **Colours of both modes** as variables in `globals.css`. Dark is the system's dark mode, light is the light one. Protein is the primary colour, carbs the secondary, fat the tertiary one, as in the pictures. "Over a target" needs to be clearly different from fat, also in the dark mode.
2. **Background** with the gradient and the two soft glows. They never move, and text above them keeps its contrast.
3. **Cards** as glass with a thin border and light at the upper edge. Without `backdrop-filter` and with "reduce transparency", they are solid.
4. **Frame:** the navigation as one pill in the bar, with the four pages that exist. "Log food" is the primary button in the bar on a wide screen, and leads to `/add`. On a phone, `/add` is reached from the today screen.
5. **Today:** the card is called "Calories remaining", below it "Budget 2,100 kcal · 68% used". The ring and the three bars as in the picture, but the remaining value of each macro stays, because the architecture demands it. Below a line, one button "Search" to `/add` instead of the three in the picture.
6. **Meals** as in the picture: name, one line with time and macros, kcal at the right. Estimates keep their mark. Entries of a saved product get the small check mark, with the text "Saved product" for screen readers.
7. **Login:** the form as in the picture, with the one field that exists. On a wide screen, the second card has the logo, "Know what comes after the number." and "Your calories, protein, carbs and fat in one calm place.", without invented numbers. `layers.jpg` and its copy in `dashboard/` go away.
8. **All other pages, dialogs and states** as if they had been part of the design.
9. **Icon and logo** keep their shapes. The icon gets the lavender of the dark mode. `npm run` scripts make the PNG files. The colours in the manifest and of the bar of the browser follow.

**Not part of it:** new data, requests or pages, a switch for the mode, the greeting, the bell, the portrait, e-mail, "Forgot password", "Create an account", "1.2M+ verified foods", new dependencies.

## 4. Rules that matter here

- Behaviour, focus, order of the Tab key and texts stay, except for those named above.
- Only `transform` is animated, and only without "reduce motion". Sizes in `rem`, no inline styles, no colour outside of `globals.css` apart from logo, icon and widget.
- A `<dialog>` is never a grid itself. `position: fixed` must not be inside of an element with `backdrop-filter`.
- Only invented data in pictures.

## 5. Acceptance criteria

1. All checks of `colors.test.ts` hold with the new colours, and the new pairs are in it: text 4.5:1, bars, ring, icons and borders of controls 3:1, also above the brightest point of a glow.
2. Every state in `states.ts` passes the existing checks in both modes and at all sizes.
3. **Side by side** in the report: today in both modes on a computer, today on a phone, and the login on a phone, each next to the picture of the design. Four files in `docs/reports/032/`, together below 1 MB, and one line for each visible difference.
4. Names of 200 characters, numbers with five digits, 200% text, and 320 px break nothing. The navigation at the bottom covers nothing.
5. Scrolling stays smooth with 50 entries: blur only where it is visible, and not on every card of a list.
6. No request to another origin, and an unchanged Content Security Policy. JavaScript per page below 200 KB, fonts below 130 KB.
7. The widget has the new colours, and its tests pass.
8. Existing tests change only for the named texts and the new structure. The report lists them. None is weakened.
9. Lint, types, unit tests, build, and all end-to-end tests in both browsers pass.

## 6. Commands

```bash
git worktree add .claude/worktrees/032-new-look -b task/032-new-look main
```

Node 24 is needed. Check `node -v`, and if it is older:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

While you work, run only affected files, for example `npm run e2e -- --reporter=dot --project=chromium-small design.spec.ts`. At the end all once, with `--fully-parallel`, `--shard=1/3` to `3/3` per browser and different numbers in `E2E_STACK`, at most three at the same time. Never use a real installation or the connector "Sammich".

## 7. Report

`docs/reports/032-new-look.md`, at most 30 lines: result, each criterion with pass or fail, differences from the pictures, changed tests, deviations, open problems.

After two failed attempts at the same problem, stop, commit what works and report it. End your reply with one line: `032 done` or `032 blocked: <reason>`.
