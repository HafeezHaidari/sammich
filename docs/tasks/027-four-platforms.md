# Task 027: Test the dashboard on the four platforms

You are a worker on Sammich, a self-hosted nutrition tracker. This task tests installation, login and the today screen in real browsers of iOS, Android, macOS and Linux, and corrects what does not work there.

## 1. Goal and context

Until now, the dashboard was only tested with the browsers of Playwright. They are not Safari and not Chrome for Android: they have no home screen, no notch, no keyboard on the screen, and WebKit's page cache could not be tested at all. Milestone 6 demands a test on four platforms. Simulators and emulators are fine, and the README has to say what was not tested on real hardware.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard", above all "Installation and offline use", "Going back", "Page for agreeing" and "Rules for its code"; "Sessions"
3. `docs/reports/026-install-and-offline.md`: what is stored, and the checklist for real devices
4. `docs/guides/install-dashboard.md`, which this task checks step by step
5. `docs/reports/024-quick-logging.md`, "iPhone shortcuts in the simulator", for how a simulator was used before
6. `docs/STATUS.md`, "To check later"
7. `dashboard/e2e/proxy.ts` and `stack.ts` for a throwaway stack with HTTPS

## 2. Scope

You may create or change only:

- `dashboard/**`: only corrections of problems that you found on one of the platforms, each with a test if the browsers of Playwright can show the problem
- `docs/guides/install-dashboard.md`: wrong or missing steps, and "What was tested"
- `README.md`: a short section "Tested platforms"
- `docs/reports/027-four-platforms.md`, and at most 12 pictures in `docs/reports/027/`, together below 3 MB

Everything else that the tests need, such as scripts, projects and certificates, stays outside of the repository.

**The platforms, in this order:**

**A. iOS Safari** in simulators of Xcode, one with the newest installed iOS and one with iOS 18. Create your own simulators and delete them at the end. Safari keeps the session cookie only with HTTPS, so put a proxy with your own certificate in front of the stack, and add its authority **only to your simulators** (`xcrun simctl keychain <device> add-root-cert`).

**B. Android Chrome** in an emulator. This computer has the emulator, but no system image. You may download the command line tools and one image with Google APIs for arm64 from Google's official server, into a temporary folder. The licence `android-sdk-license` was already accepted on this computer. **If another licence would have to be accepted, or an account is needed, stop with this platform and document it.** `adb reverse` makes the stack reachable as `http://localhost`, which Chrome treats as secure.

**C. Linux Chromium** in a container with a normal window on a virtual screen, from the packages of a distribution, not the one of Playwright.

**D. macOS Safari.** Do only what works without changing this computer: no certificate in the user's keychain, no change in Safari's settings, no automation that has to be allowed first, and no use of the user's open windows. If this leaves nothing to test, say so. The user then tests it with the checklist from point 6 of the report.

## 3. What to test

On each platform, with invented data, in the light and the dark mode where it changes something:

1. **Install** exactly as the guide says. Are all names of buttons and menus right? Icon on the home screen or in the list of apps: complete, sharp, no white or black edge.
2. **Open the installed app:** own window without the bar of the browser, colour of the bar at the top, nothing below the notch or the home indicator, in both orientations.
3. **Login** in the installed app with the keyboard on the screen: the field and the button stay reachable. Close the app completely and open it again: still logged in. Does it share the login with the browser?
4. **Today screen:** with targets, without targets, over a target, with estimates and long names. Navigation at the bottom while the page is scrolled and while the address bar of the browser shrinks.
5. **Edit and delete an entry:** dialog with the keyboard, pickers for date and time, and on Android the back button while a dialog is open.
6. **Offline:** stop the proxy and open the app. The old day with its mark and time, the other pages say that Sammich cannot be reached. Start it again: "Try again" works. On Android and Linux also with the airplane mode or its equivalent: the page loads by itself.
7. **Going back** with the gesture or the button after a change on another page: new values. In Safari, this is the first test with its real page cache.
8. **`/connect`** in the browser: the question, "Refuse", and then going back. The decision is never offered again. Also when the browser opens while the app is installed.
9. **Update:** a second build as in `offline.spec.ts`. The installed app shows it at the next start.
10. **Logout,** then offline: no values.

## 4. Non-goals

- No new features, no change of the design, no own "Install" button
- No change of the backend, a contract or `deploy/`. If one seems necessary, document it.
- No test of the widget or quick logging
- No new dependency and no new job in CI
- No real device, no Apple or Google account, no public address or tunnel

## 5. Acceptance criteria

1. Each point of section 3 has a result for A, B and C: pass, fail and corrected, or not possible with the reason. Nothing is called tested that was only read about.
2. The results come from the real browser of the platform, and the report names the version of system and browser.
3. Every problem that breaks installation, login, the today screen or a rule of `docs/ARCHITECTURE.md` is corrected and tested again on the platform where it was found. Others are listed with a suggestion.
4. Every correction in `dashboard/` has a test that fails without it, or a reason why the browsers of Playwright cannot show it. No existing test is weakened.
5. The steps of the guide for the tested platforms are the ones that really worked. The guide says what was tested in a simulator, what in an emulator, and what nowhere.
6. `README.md` has the section "Tested platforms" with at most ten lines: what was tested where, and what was not tested on real hardware.
7. The proof is in the report: for each platform at least one picture of the installed app with the today screen, and one offline. Look at every picture yourself. No picture has a password, a token, the name of a person, or anything of the user's own windows.
8. If anything in `dashboard/` changed: lint, type check, unit tests, build and all end-to-end tests pass in both browsers. If not, only `git diff --stat main` as proof that nothing changed.
9. At the end, everything you started, created or downloaded is gone: simulators, emulator, image, containers, volumes, certificates and temporary files. The report lists it.

**Hints**

- **Simulator:** use the tools of your session for the iOS simulator if it has them. Otherwise a small project with XCUITest outside of the repository can control Safari (`com.apple.mobilesafari`) and the home screen (`com.apple.springboard`). If the user refuses access to a simulator, do not go around it.
- A simulator uses the network of this computer, so it has no airplane mode. Stopping the proxy is the test there.
- The keyboard on the screen only appears if the simulator does not use the one of the computer.
- **Android:** Chrome can be controlled with `adb forward tcp:9222 localabstract:chrome_devtools_remote`, and the system with `adb shell input` and `uiautomator dump`. For an address that Google cannot reach, Chrome may only create a shortcut instead of an app. Describe what happened.
- **Chromium on Linux:** over CDP, `PWA.install` and `PWA.launch` work for a visible browser. It counts as a test of the installation, but also look at how the button in the window looks.
- The start of the service worker needs one visit with a login. Wait until its files are stored before you go offline.
- Text in pictures can be too small to judge. Look at parts of them enlarged.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/027-four-platforms -b task/027-four-platforms main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

Docker must run. Start the throwaway stack with your own project name and a port that is free. Never use the user's installation or the connector "Sammich". Never stop or change a simulator, emulator, container or window that you did not start.

Before finishing, only if `dashboard/` changed: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build` and `npm run e2e` there. With different numbers in `E2E_STACK`, up to four runs work at the same time, with `--fully-parallel` and `--shard=1/3`, `2/3` and `3/3` per browser as in CI.

Commit all your work on your branch, including the report. Do not merge or push. Keep the worktree.

## 7. Report

Write `docs/reports/027-four-platforms.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Result** in at most five sentences
2. **Table:** the points of section 3 as rows, the four platforms as columns, with the versions
3. **Problems found:** what happens, where, the cause, the correction and its test, or a suggestion
4. **Changes:** files with one line each
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Checklist for the user,** only what a simulator cannot show: at most ten steps for a real iPhone, and at most five for Safari on a Mac, with the user's own installation. Each step says what should happen.
7. **Test output,** if code changed
8. **For the architecture document,** **Deviations**, **Open problems**, and what was removed at the end

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `027 done` or `027 blocked: <reason>`.
