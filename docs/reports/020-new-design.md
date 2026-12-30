# Report 020: New design of the dashboard

The login, the today screen, the targets, the tokens, all dialogs, the 404 page and all states have the design of `docs/design/aerocal/`, in light and dark mode. Requests, forms, messages and focus are unchanged.

## Changes

| File | Change |
|---|---|
| `dashboard/src/app/globals.css` | colours of both modes, fonts, radii, spacing, shadows, motion, and the shared classes. The only file with colours. |
| `dashboard/src/app/fonts.ts`, `src/fonts/` | the three fonts as WOFF2 for Latin and Latin Extended, with their licences |
| `dashboard/src/app/layout.tsx` | the fonts, and `viewport-fit=cover` for the safe areas |
| `dashboard/src/app/icon.svg`, `src/images/layers.webp` | the new icon, and the picture of the login with 860 × 860 pixels |
| `dashboard/src/components/Brand.tsx`, `Icons.tsx` | logo with the name, and inline icons |
| `dashboard/src/components/Screen.tsx` | bar at the top, navigation, and scrolling to a control that gets the focus from the keyboard |
| `dashboard/src/components/Nutrients.tsx` | card "Daily stack" with the ring and the bars |
| `dashboard/src/components/Entries.tsx`, `Today.tsx` | "Today's meals" as cards, in two columns from 48 rem on |
| `dashboard/src/components/Login.tsx` | new layout, and the button that shows the password |
| other CSS modules | shapes and colours of the design |
| `dashboard/e2e/design.spec.ts`, `src/app/colors.test.ts`, `src/components/Login.test.tsx` | new tests |
| `dashboard/e2e/states.ts` | five new states: password shown, 0%, 100%, 250%, and 20 entries with difficult names |
| `dashboard/playwright.config.ts`, `e2e/screenshots.spec.ts` | `npm run screenshots` now makes pictures at 375 px and at 1280 px |
| `dashboard/vitest.config.mts`, `vitest.setup.ts` | jsdom has no `scrollIntoView`, so the unit tests get an empty one |
| `clients/ios-widget/Sammich.js` | the values of the seven colour constants |

## Comparison with the design

On the left the design, on the right the built screen, with the values of the design as invented data.

![Login at 390 px](020/login-390.png)
![Login at 1280 px](020/login-1280.png)
![Today at 390 px](020/today-390.png)
![Today at 1280 px](020/today-1280.png)

**Both screens**

| Difference | Reason |
|---|---|
| The logo replaces the three bars. | required by the task |
| Borders of inputs and secondary buttons are darker. | `outline` instead of `outline-variant`, as `ARCHITECTURE.md` says |
| Cards are opaque. Only the bars are translucent, with 90% instead of 80%. | readable without `backdrop-filter`. On this background, the difference is hardly visible. |
| Cards have 19.5 px of padding on a phone with 390 px. In the design, large cards have 24 px and meals 16 px. | more space for long values and enlarged text |
| Icons are drawn anew and look slightly different. | no icon font |

**Login**

| Difference | Reason |
|---|---|
| no e-mail, "Forgot password?", "Keep me signed in" and "Create an account". The card is therefore lower and everything is centred again. | left out by `ARCHITECTURE.md` |
| "Owner password", and "Log in" on the button | existing texts stay |
| "Log in to Sammich" below the heading | It was the heading until now. The sentence of the design names the e-mail. |
| other sentence and four chips on the large screen | required by the task |
| The picture has more colours, with a green layer. | The pictures of the design are stored with few colours. The built screen shows `layers.jpg`. |
| The badge on the large screen has 36 px instead of 40 px. | the same component as in the bar |

**Today**

| Difference | Reason |
|---|---|
| no greeting, streak, water, activity, "Log meal", notifications, meal types and filters | left out by `ARCHITECTURE.md` |
| "Log out" in the bar. On a phone, the bar is 8 px higher. | required by the task, with a target of 44 px |
| "Targets" and "Tokens" instead of "Meals" and "Trends" | required by `ARCHITECTURE.md` |
| The date is 12/30/2026. | Dates are digits only, because the texts are English whatever the language of the browser is. |
| "Daily stack" has the full width on the desktop. | The cards next to it do not exist. |
| Next to the name of a macro is what remains. What was eaten is below the bar, so the card is higher. | The contract requires the remaining value, and the existing texts stay. |
| "1,420 of 2,100 kcal eaten" below the heading on both sizes, instead of "Calorie target" and a line "Consumed" on the desktop | the same information once, with the existing text |
| The ring is up to 12 px larger. | space for five digits |
| The track of the ring is bluer on the desktop. | `surface-variant`, as in the HTML of the design |
| Meals have the button "Edit" and the mark "Estimate", and are higher. | existing functions |
| "Protein 24 g" instead of "24g protein" or "24g P" | existing texts stay |
| The kcal are on the line of the name and never break. | hint of the task |
| straight apostrophe in "Today's meals" | written like this in the task and in all other texts |
| time of the data and "Refresh" at the end | existing functions |

Not visible in the pictures: on a phone, the bar at the top scrolls away. Together with the navigation, two fixed bars would leave little space with enlarged text.

## How to use it

1. Colours, spaces, radii and fonts are variables in `globals.css`. A new colour goes there, for both modes, and into the pairs of `colors.test.ts`.
2. `--protein`, `--carbs` and `--fat` are only for bars and icons, never for text.
3. `Screen` is the frame of every page behind the login. A new page is added to `LINKS` there, with an icon.
4. Classes: `card`, `chip`, `button`, `primary`, `danger`, `muted`, `icon`, and `narrow` for a page with one card.
5. `Field`, `NumberField`, `FormErrors` and `Form.module.css` for forms, `Dialog` and `Question` for dialogs.
6. Headings of sections outside of cards use `--font-heading`, large numbers `--font-number`.
7. `Brand` shows the logo with the name. With `plain`, it has one colour.
8. Only `transform` may be animated, inside of `prefers-reduced-motion: no-preference`.
9. A layout with a fixed bar must keep `scroll-margin-block` of `main *` correct.

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| all that look for the heading "Today" | `exact: true` | "Today's meals" contains it too |
| `today`, `entries` and `targets.spec.ts` | region "Daily stack" instead of "Energy" | One card holds both now. Texts that had to match completely still do. |
| "full day with estimates …" | What remains is the largest **number**, not the largest text. | The headings of the design are larger than the number in the ring. `ARCHITECTURE.md` says "the largest number". |
| "values over the target" | looks for the warning icon next to "kcal over", and for the ring by its name | The ring is an SVG too, and the card has four bars. |
| "all numbers equal the answer of the API" | order of the numbers, and the percentage | It is visible now, and what was eaten is above the ring. In a meal, the kcal follow the amount. |
| `expectScreenToMatch` in `entries.spec.ts` | order of the texts of a meal | The name is first. |
| "everything works with the keyboard" | The links are before the heading, so it goes back to them. | order of the frame |
| "no violation of the policy …" | also requires that three fonts and the picture were loaded | criterion 6 |
| `Nutrients.test.tsx` | renders the whole card, and has new cases for 0%, 100%, 250% and no target | "Energy" is a part of the card now |

`tabKey` moved from `quality.spec.ts` to `fixtures.ts`, because two files use it.

## Test output

Node 24.24.0, on macOS with Apple silicon.

```text
npm ci                      added 422 packages
npm run lint                no errors, no warnings
npm run typecheck           no errors
npm test                    Test Files 12 passed (12), Tests 210 passed (210)
npm run build               Compiled successfully
node --test (widget)        tests 221, pass 221, fail 0

End-to-end tests, all three sizes, in four parts as in CI (--fully-parallel --shard)
chromium 1/2                267 passed (10.2m)
chromium 2/2                267 passed (10.1m)
webkit 1/2                  265 passed, 2 skipped (11.5m)
webkit 2/2                  266 passed, 1 skipped (11.5m)

20 times in a row at 375 x 667: design.spec.ts and the keyboard tests
chromium                    540 passed
webkit                      520 passed, 20 skipped
the five new states         100 passed in chromium, 100 passed in webkit

npm run screenshots         138 passed (69 states at 375 px and at 1280 px)
```

The skipped test is always the one for the safe areas. Only Chromium can set them in tests.

**Contrast** (WCAG, rounded down). `colors.test.ts` checks 36 pairs in each mode.

| On top | Below | Light | Dark |
|---|---|---|---|
| border of inputs and buttons | card | 4.47 | 5.15 |
| border of buttons | darkest or lightest end of the background | 3.77 | 4.78 |
| ring | its track | 5.34 | 5.51 |
| bar for protein | track | 5.63 | 8.46 |
| bar for carbs | track | 3.34 | 3.51 |
| bar for fat | track | 3.05 | 3.84 |
| bar and ring over a target | track | 4.99 | 5.50 |
| icon for carbs | card | 4.09 | 4.00 |
| icon for fat | card | 3.74 | 4.37 |
| border and icon of a warning | its surface | 4.74 | 7.73 |
| green filling of the logo | badge | 3.43 | 3.43 |
| muted text | end of the background | 7.92 | 8.93 |
| text "over" | card | 6.46 | 9.65 |
| text of the main button | its lighter end | 4.79 | 7.69 |

The track itself is only 1.22 and 1.13 against the card, as in the design. The same information is there as text: what was eaten, the target and what remains.

**Sizes**

| What | Size | Limit |
|---|---|---|
| scripts of each of the three pages, compressed | 6 files, 151,280 bytes (149,313 in report 019) | 200 KB |
| fonts of the today screen in English | 3 files, 110,212 bytes | 130 KB |
| fonts of the login, targets, tokens and 404 page in English | 2 files, 74,260 bytes | 130 KB |
| Latin Extended, only for names that need it | 33,540, 10,968 and 20,264 bytes | |
| picture, only for the login | 17,092 bytes | 60 KB |

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | pass | see "Test output". `npm run e2e` ran in four parts, like in CI. |
| 2 | pass | "Comparison with the design". The four pictures have 496 KB together. |
| 3 | pass | "accessibility of …" for all 69 states, and `colors.test.ts` for the contrasts above. The lowest is 3.05. |
| 4 | pass | "never covers a control with the focus or the end of …" for the three pages with 100% and 200% text, forwards and backwards, with 20 entries and 19 or more tokens. **The safe areas were tested only in Chromium.** WebKit uses the same CSS. |
| 5 | pass | "Changed existing tests" |
| 6 | pass | "no violation of the policy …" in both browsers, with the fonts and the picture. The backend is unchanged. |
| 7 | pass | `Nutrients.test.tsx` and "the ring and the bars have a name and a value". Over a target, there is the word "over" and an icon. |
| 8 | pass | "long names and large numbers break no layout" in the three languages at the three widths, for the today screen. Labels of tokens have their own existing test. |
| 9 | pass | "nothing moves if the system asks for less motion", "everything stays readable without a blurred background", and the contrast above text behind the bar in `colors.test.ts` |
| 10 | pass | tests for scripts, fonts and the picture, and "text is visible before the fonts have arrived" |
| 11 | pass | "the button for the password keeps the focus, the text and the cursor", and `Login.test.tsx` for hiding before the answer. No password manager was tried. |
| 12 | pass | "has no colour in any other file" and "has the same colours as the widget" |
| 13 | pass | see "Test output". In WebKit without the test for the safe areas. |

All 69 states were looked at in both modes at 375 px and 1280 px in Chromium. That led to three corrections: the date in dialogs was cut at 375 px, the buttons in dialogs had different heights, and "Fat" was alone in a row of the form for targets.

## Not tested on real devices

- Safari on an iPhone: the safe areas, the navigation while the address bar shrinks, and the keyboard of the phone with the button for the password
- password managers. The names and `autocomplete` of the fields are unchanged, but no password manager was tried.
- screen readers, and Windows with high contrast
- the widget with its new colours

## Deviations

1. **Cards in dark mode use `surface-container`,** not `surface-container-lowest`, which is darker than the page there. The background ends in a mix of `surface` and `secondary-container`, as in the design.
2. **Focus outlines use `primary` instead of `sky-glow`,** which has only about 2.3:1 on white.
3. **Colours do not fade, and dialogs only move.** The design also animates colours and opacity. Half-faded text has too little contrast for a moment.
4. **The picture is a CSS background.** It is only decoration. Imported in the script, Next.js made an extra file of 178 bytes that the server does not compress, and the existing test for compression failed.
5. **The families of the fonts are named in `fonts.ts`** with `next/font/local`, a part of Next.js. With plain `@font-face`, Next.js added a `preconnect`, which WebKit reports in the console.
6. **A control that gets the focus from the keyboard is scrolled into view by a script,** because WebKit ignores `scroll-margin` and `scroll-padding` for the Tab key.
7. **The password field turns off spelling and automatic capitals,** because some browsers send visible text to a server to check it.
8. **Labels of fields have 12 px as in the design, but the text of inputs has 16 px instead of 14 px.** Below 16 px, Safari on the iPhone zooms in.
9. **On a phone, Tab reaches the navigation before "Log out" and the content,** although it is at the bottom. Its place in the page is the same for all sizes.

## Open problems

- **CI has not run.**
- **`docs/STATUS.md`, `docs/HANDOVER.md` and `docs/INDEX.md` need an update,** which the task does not allow.
