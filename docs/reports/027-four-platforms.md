# Report 027: Test the dashboard on the four platforms

## Result

On iOS (simulator, Safari 26.3 and 18.6) and on Linux (Chromium 156), all ten points pass after two corrections. Both problems only showed on the iPhone: Safari stretched the dialog for editing to the whole screen, and it enlarged some texts in landscape. **Android was not tested:** every system image with a usable Chrome needs a licence that was not accepted on this computer, so I stopped there as the task demands. **Safari on the Mac was not tested either,** because nothing works there without changing the computer. Nothing was tested on real hardware.

## Table

| Point | iOS 26.3 and 18.6, Safari, simulators iPhone 17 Pro and iPhone 16 | Android Chrome | Debian 13, Chromium 156.0.8078.159, arm64, window on a virtual screen | macOS 26.6.2, Safari 26.6.2 |
|---|---|---|---|---|
| 1 Install, icon | pass. The guide missed a step for iOS 26 and named a switch that iOS 18 does not have: corrected | not possible | pass, through the menu. The guide had another name for the entry: corrected | not possible |
| 2 Own window, colour of the bar, notch, both orientations | pass, with note 1. Text in landscape: **failed, corrected** | not possible | pass. A window has no orientations; narrow and wide were tested | not possible |
| 3 Login with keyboard, still logged in, shared login | pass, with note 2. The login is **not** shared with Safari | not possible | pass, with a hardware keyboard. The login is shared with the browser | not possible |
| 4 Today screen in all states, navigation while scrolled | pass | not possible | pass, dark mode with note 3 | not possible |
| 5 Edit and delete, keyboard, pickers | **failed, corrected**, then pass | not possible | pass | not possible |
| 6 Offline, "Try again" | pass with a stopped proxy. A simulator has no airplane mode | not possible | pass, stopped and without a network. The page loaded by itself after 0.2 seconds | not possible |
| 7 Going back after a change | pass, with Safari's real page cache | not possible | pass, with the real page cache | not possible |
| 8 `/connect`, "Refuse", going back | pass. Opens in Safari although the app is installed | not possible | pass. Opens in a tab, with a button "Open in app" | not possible |
| 9 Update | pass at the next start | not possible | pass at the next start, in both directions | not possible |
| 10 Logout, then offline | pass, no values | not possible | pass, no values, with note 4 | not possible |

**What was seen on which iOS version:** points 1 to 3 and 6 to 10 on both. Of point 4, the day over a target was seen on 26.3 and the day without targets on 18.6, the rest on both. Of point 5, the calendar, moving to another day, the estimate and deleting were tried on 26.3, the time and the amount on 18.6. Going back was tested in Safari on 26.3 and in the installed app on 18.6. The page cache is proven by the requests: going back asked only the API and loaded no page.

**Notes**

1. Turning the phone back from landscape leaves the page scrolled by the height of the bar at the top, see "Problems" 3.
2. The keyboard first covers the field on iOS 26 and the button on iOS 18, see "Problems" 4.
3. The container has no desktop with a setting for the dark mode. It was switched on with Chromium's own emulation in the visible window. The bar of the window followed.
4. This needs a normal close of the window, see "Problems" 5.

**Why Android was not possible:** Google's list of packages (`sys-img2-3.xml`) names a licence for each image. For arm64 with Google APIs, everything from Android 10 on needs `android-sdk-arm-dbt-license`, also the images with the Play Store. Only `android-sdk-license` was accepted here, which leaves Android 5 to 9. I downloaded and started Android 9 with it: it has no Chrome, only a WebView 66 from 2018. The images without Google APIs have the accepted licence too, but no Chrome either. Nothing was accepted.

**Why Safari on the Mac was not possible:** Safari keeps the login only with HTTPS. My certificate would have to be trusted in the keychain. Automation has to be switched on in Safari's settings, and the open windows belong to the user. All three are excluded.

## Problems found

**Corrected**

1. **The dialog for editing filled the whole screen** (iOS 26.3 and 18.6). Its rows were spread apart, "Delete entry" was twice as high, and with the keyboard the title was above and the buttons below the visible part.
   - Cause: Safari stretches a modal `<dialog>` that is a grid itself. A page with nothing but a dialog shows it too: 682 px instead of 374 px. `height`, `max-height` and `align-self` do not help.
   - Correction: the dialog is a flex column. Tested again on both versions: title, fields and all buttons fit above the keyboard.
   - Test: "the dialog is no grid …". Playwright's WebKit 27.2 does not have the bug, so the test looks at the cause and not at the height.
2. **Some texts were larger in landscape** (iOS 26.3 and 18.6), for example "57.8 of 150 g eaten".
   - Cause: `globals.css` had the rule against it, but the build removed `-webkit-text-size-adjust`. Next.js builds for Safari on the desktop, which does not need the prefix. The iPhone knows only the prefix.
   - Correction: only the property with the prefix is written, and the build keeps it. Chromium knows it as well. Tested again on both versions.
   - Test: "the build keeps the rule …" reads the built CSS, because only a phone enlarges texts.

**Not corrected,** because none of them breaks installation, login, the today screen or a rule of the architecture

3. **After turning the phone back to portrait,** the installed app stays scrolled by about 60 px, the height of the area around the island. The bar is then next to the Dynamic Island (26.3) or above the screen (18.6), until the page is scrolled. iOS does this. *Suggestion:* leave it, or scroll to the top after turning if the page was at the top before.
4. **The keyboard over the login in the installed app:** on iOS 26.3 it covers the password field after the first tap, until the first letter is typed. On 18.6 it covers "Log in" until the page is scrolled. The return key logs in on both. Probable cause: the field already has the focus from the start, so iOS does not scroll to it. *Suggestion:* scroll to the form when `visualViewport` gets smaller.
5. **Chromium writes its storage with a delay.** When I killed it within seconds after the logout, the old day was there again offline, although the page had removed it. In the same way, a login was lost. With a normal close, both were right. *Suggestion:* accept it. A page cannot force the browser to write.

## Changes

| File | Change |
|---|---|
| `dashboard/src/components/Dialog.module.css` | flex column instead of grid |
| `dashboard/src/app/globals.css` | only the prefixed `text-size-adjust` |
| `dashboard/e2e/design.spec.ts` | two new tests |
| `docs/guides/install-dashboard.md` | "What was tested", steps for iOS 26 and 18, name of the entry in Chrome |
| `README.md` | section "Tested platforms" |
| `docs/reports/027/` | 10 pictures, 1.6 MB |

## Proof

| | Today | Offline | Other |
|---|---|---|---|
| iOS 26.3 | [today](027/ios-26-today.png), [over a target](027/ios-26-over-target.png) | [offline](027/ios-26-offline.png) | [home screen](027/ios-26-home-screen.png), [dialog before and after](027/ios-26-dialog-before-after.png) |
| iOS 18.6 | [today](027/ios-18-today.png) | [offline](027/ios-18-offline.png) | |
| Linux | [light](027/linux-today.png), [dark](027/linux-today-dark.png) | [offline](027/linux-offline.png) | |

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | pass | table above. For Android, each point has "not possible" with one reason for all. |
| 2 | pass for iOS and Linux | versions from the browsers themselves and from the user agent in the proxy's log |
| 3 | pass | problems 1 and 2 were tested again on both iOS versions. 3 to 5 are listed with a suggestion. |
| 4 | pass | Both new tests fail in both browsers with the old styles (4 of 4), and pass with the corrected ones. No existing test was changed. |
| 5 | pass | the steps for iOS and Chrome are the ones I tapped and clicked. The guide says what was tested where, and what was not. |
| 6 | pass | the section has seven lines |
| 7 | pass for iOS and Linux, **not possible for Android and macOS** | I looked at every picture. The data is invented. |
| 8 | pass | output below |
| 9 | pass | "What was removed" |

## Checklist for the user

With your own installation, after its update to this version.

**iPhone**

1. Install Sammich as in the [guide](../guides/install-dashboard.md). Every button has the name from the guide, and the icon is sharp.
2. Open it and log in with your password manager or Face ID. It fills in the password, and you see today.
3. Restart the phone and open Sammich. You are still logged in.
4. Tap **Edit** at an entry. The dialog is a card in the middle, not the whole screen, and **Save** can be reached above the keyboard.
5. Turn on the airplane mode and open Sammich. Today appears with "Old data" and the right time.
6. Turn it off while Sammich is open. The page loads by itself, and "Old data" disappears.
7. Leave the airplane mode on over midnight and open Sammich. Yesterday is not shown.
8. Change an entry of an earlier day in **History** and swipe back. The week shows the new value.
9. Connect an AI app. The question opens in Safari or inside of the AI app, and you can decide there after logging in.
10. Leave Sammich unused for more than a week and open it. You are still logged in.

**Safari on a Mac**

1. Install it with **File > Add to Dock**. The names are the ones of the guide, and the icon has no white edge.
2. Open it from the Dock and log in. The window has no address bar. Quit and open it again: you are still logged in.
3. Click **Edit** at an entry. The dialog is as high as its content.
4. Turn off Wi-Fi and open it again. Today appears with "Old data". Turn Wi-Fi on: it loads by itself.
5. Log out, turn off Wi-Fi and open it. No values are shown.

## Test output

Node 24.24.0, macOS with Apple silicon.

```text
npm ci               added 422 packages, found 0 vulnerabilities
npm run lint         no errors, no warnings
npm run typecheck    no errors
npm test             Test Files 19 passed (19), Tests 359 passed (359)
npm run build        Compiled successfully
npm run e2e          1896 passed, 48 skipped, 0 failed, in the six parts of CI

chromium 1/3   324 passed              10.1 min
chromium 2/3   321 passed,  3 skipped   9.7 min
chromium 3/3   321 passed,  3 skipped   7.8 min
webkit 1/3     312 passed, 12 skipped  11.2 min
webkit 2/3     309 passed, 15 skipped  10.9 min
webkit 3/3     309 passed, 15 skipped   9.1 min
```

The 48 skipped tests are the same as in 026. The 12 additional ones are the two new tests at three sizes in two browsers.

## For the architecture document

1. "Rules for its code": **a `<dialog>` is never a grid itself,** because Safari 18 and 26 stretch it to the height of the screen.
2. "Rules for its code": **the build removes prefixes that only the iPhone needs,** because Next.js knows only Safari on the desktop. A new property with `-webkit-` has to be checked in the built CSS.
3. "Installation and offline use": on the iPhone, the installed app has its own login and storage. On Linux, it shares both with Chromium.
4. `docs/STATUS.md`, "To check later": going back with Safari's real page cache works, `/connect` opens in Safari on the iPhone, and the safe areas and the navigation while the address bar shrinks are right in the simulator. The icon, the keyboard over a dialog and the pickers too.
5. Milestone 6 asks for a test on four platforms. Android and macOS are open.

## Deviations

- **Android 9 was downloaded** although it was unlikely to help, because its licence was accepted and only starting it could show whether it has Chrome.
- Google's `sdkmanager` is now a wrapper: it loaded another tool, "Android CLI", and a second emulator without asking. Both came from Google's server under the accepted licence, and both are removed. Its first call ran before I knew about its usage statistics, so they were not switched off.
- For the update on Linux, the version with the corrections, the old one and then the corrected one again were used. On iOS, the old one was installed and the corrected one was the update.
- In the simulators, `/connect` was opened with `simctl openurl`, like a link from another app. `assistant.example` does not exist, so the browser showed its error page after the decision.
- The simulators were changed to English, to compare the names in the guide.
- The end-to-end tests ran from copies of the worktree, four parts at the same time.
- `docs/STATUS.md` and `docs/INDEX.md` were not in the scope.

## Open problems

- **Android Chrome needs a decision by the user:** accept `android-sdk-arm-dbt-license`, or test with a real phone. The back button of Android with an open dialog, the navigation while the address bar shrinks and the maskable icon were never seen on Android.
- **Safari on a Mac** needs the checklist above.
- Problems 3 to 5 above.
- The iPad was not tested.

## What was removed

- two simulators of my own. No existing simulator was started or changed.
- the emulator, its image, the command line tools and what they left in `~/.android` and `~/.emulator_console_auth_token`. The adb server that I had started was stopped. The installed Android SDK was not changed.
- the throwaway stacks with containers, volumes, networks and images, also those of the end-to-end tests
- the certificates, which were only trusted by the two simulators, the passwords, the proxy, scripts, pictures and Node 24 in the temporary folder
- **Left:** Docker's build cache, which is shared with other projects, the image `debian:trixie`, which was there before, and `dashboard/node_modules`, `.next` and `out` in the worktree, which Git ignores
