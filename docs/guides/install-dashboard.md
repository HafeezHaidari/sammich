# Install the dashboard as an app

The dashboard can be on the home screen of a phone or in the Dock or taskbar of a computer. It then has its own icon and opens in its own window, without the bar of the browser. Nothing comes from a store, and updates arrive by themselves.

You need the address of your dashboard with `https://`, for example `https://sammich.example.com`, see [Install Sammich on your own machine](self-hosting.md). On the computer that runs Sammich, `http://localhost:8080` works too, but not in Safari.

**What was tested:** the requirements for the installation in Chromium, and the pages in Chromium and WebKit on a computer. No real phone was tested yet. The names of the buttons are from the linked pages of Apple, Google and Microsoft in December 2026 and can differ in your version.

- [iPhone and iPad](#iphone-and-ipad)
- [Android](#android)
- [Mac with Safari](#mac-with-safari)
- [Windows, Linux and Mac with Chrome or Edge](#windows-linux-and-mac-with-chrome-or-edge)
- [Without a connection](#without-a-connection)
- [Remove the app](#remove-the-app)

## iPhone and iPad

1. Open your dashboard in Safari.
2. Tap the button for the page menu and then **Share**. If your tab bar is at the top or the bottom, tap the **Share** button directly.
3. Tap **Add to Home Screen**. If it is missing, scroll to the end of the list, tap **Edit Actions** and add it.
4. Turn on **Open as Web App** and tap **Add**.
5. Open Sammich from the home screen and log in. The app may not know your login in Safari.

Source: [Turn a website into an app in Safari on iPhone](https://support.apple.com/guide/iphone/open-as-web-app-iphea86e5236/ios)

## Android

1. Open your dashboard in Chrome.
2. Tap **More** (⋮), then **Install and create shortcut**, then **Install**. Older versions call the first one **Add to Home screen**.
3. Follow the instructions on the screen.

Source: [Use web apps on Android](https://support.google.com/chrome/answer/9658361?hl=en&co=GENIE.Platform%3DAndroid). For Firefox, see [its own page](https://support.mozilla.org/en-US/kb/use-web-apps-firefox-android).

## Mac with Safari

You need macOS Sonoma 14 or later.

1. Open your dashboard in Safari.
2. Choose **File > Add to Dock**, or click the **Share** button and then **Add to Dock**.
3. Click **Add**.
4. Open Sammich from the Dock and log in. The app shares no cookies with Safari, so it needs its own login.

Source: [Use Safari web apps on Mac](https://support.apple.com/en-us/104996)

## Windows, Linux and Mac with Chrome or Edge

**Chrome:** open your dashboard, select **More** (⋮) at the top right, then **Cast, save, and share > Install page as app**. Some versions also show an icon for it at the right end of the address bar.

**Edge:** open your dashboard, select **Settings and more** (…), then **More tools > Apps > Install this site as an app**.

Sources: [Use web apps on a computer](https://support.google.com/chrome/answer/9658361?hl=en&co=GENIE.Platform%3DDesktop), [Install, manage, or uninstall apps in Microsoft Edge](https://support.microsoft.com/en-us/edge/install-manage-or-uninstall-apps-in-microsoft-edge). For Firefox on Windows, see [its own page](https://support.mozilla.org/en-US/kb/web-apps-firefox-windows).

## Without a connection

After one visit with a login, the dashboard also opens without a connection, installed or in the browser.

- **Today** shows the last day that this device has loaded, with the time and the mark **Old data**. After midnight, it is not shown any more.
- **History, Targets and Tokens** open, but only say that Sammich cannot be reached.
- **Changes need a connection.** Nothing is saved for later.
- When the connection comes back, the page loads by itself. If your server was down instead, use **Try again**.

That day is stored in the browser of this device, not encrypted by Sammich. It is removed when you log out. If you revoke the login on another device, it is removed as soon as this one reaches the server again.

Browsers can delete stored files, for example when space is short or after a long time without a visit. The next visit with a connection stores them again. Safari and private windows can have stricter rules.

## Remove the app

Your meals are on your server, so removing the app deletes none of them. Log out first, or revoke its login on the page **Tokens** of the dashboard.

- **iPhone and iPad:** touch and hold the icon, then remove it like any other app.
- **Android:** open **Settings > Apps > See all apps**, tap Sammich, then **Uninstall**.
- **Mac with Safari:** in the Finder, choose **Go > Home**, open **Applications**, and drag Sammich to the Trash.
- **Chrome:** open the app, select **More** (⋮), then **Uninstall Sammich**.
- **Edge:** open `edge://apps`, select **Details** below Sammich, then **Uninstall**.
