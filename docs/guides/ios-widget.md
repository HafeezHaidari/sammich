# Add the widget to your iPhone

The widget shows how much is left today, on the Home Screen or the Lock Screen. You need about 10 minutes.

**Before you start**

- **On the Lock Screen, anybody who sees your phone can read the values,** also while it is locked. Use only the Home Screen if you do not want that.
- **iOS decides when the widget refreshes.** After a meal, it can take a while until the widget changes, sometimes hours. That is why it always shows the time of its values, or at least the day where there is no space. Open the dashboard for the current state.

## Requirements

- An iPhone with iOS 17 or newer
- Sammich with a public address that starts with `https://`, see [Install Sammich on your own machine](self-hosting.md)

## 1. Install Scriptable

Install the free app [Scriptable](https://apps.apple.com/app/scriptable/id1405459188) from the App Store. You need version 1.8.5 or newer.

## 2. Create a token

The widget needs its own token, which can only read the current day. Treat it like a password. It is shown only once.

- **On the iPhone:** open the page `/tokens` of your dashboard, for example `https://sammich.example.com/tokens`. Create a token of the kind `WIDGET` with the name `iPhone widget`, and copy it.
- **Or on the server,** in the folder `sammich`:

  ```bash
  ./sammich.sh token WIDGET "iPhone widget"
  ```

  Then bring it to the iPhone in a safe way, for example with your password manager. Do not send it by e-mail or chat.

## 3. Add the script

1. On the iPhone, open [Sammich.js](https://github.com/HafeezHaidari/sammich/blob/main/clients/ios-widget/Sammich.js) and copy the whole text. If you have the files of Sammich on a computer, it is `clients/ios-widget/Sammich.js`.
2. Open Scriptable and create a new script.
3. Paste the text and name the script `Sammich`.

If you copied the token first, copy it again now, because the script has replaced it on the clipboard.

## 4. Connect it

1. Run the script in Scriptable.
2. Enter the address of your server, for example `https://sammich.example.com`, without anything after the name.
3. Enter the token and tap **Connect**.

The script checks both with your server. If something is wrong, it says what, and saves nothing. After **Connected**, tap **OK**.

To see what the widget looks like, run the script again and choose **Preview**.

The address and the token are saved in the Keychain of the iPhone. Other scripts in Scriptable may be able to read them there, so add only scripts that you trust.

## 5. Add the widget

**Home Screen**

1. Touch and hold an empty area until the apps jiggle.
2. Tap **Edit** in the upper-left corner, then **Add Widget**.
3. Select Scriptable, choose the small or medium size, and tap **Add Widget**.
4. Tap **Done**.
5. Touch and hold the new widget, tap **Edit Widget**, and choose the script `Sammich`.

**Lock Screen**

1. Touch and hold the Lock Screen until **Customize** appears, and tap it.
2. Tap **Add Widgets** and select Scriptable. For the line above the clock, tap that line instead.
3. Tap the new widget and choose the script `Sammich`.
4. Close the list and tap **Done**.

| Size | What it shows |
|---|---|
| Small | kcal, protein, carbs and fat |
| Medium | the same with bars, and why values are old |
| Lock Screen, rectangular | kcal and protein |
| Lock Screen, circular | kcal and the day |
| Lock Screen, line above the clock | kcal |

"Left" and "over" compare with your target. Without a target, the widget shows what you have eaten.

Tapping the widget opens your dashboard. You may have to log in there once.

## What the texts mean

| Text | Meaning |
|---|---|
| **As of Tue 18:42** | The values are from this time, in the timezone of your server. |
| **Old: Tue 18:42** | The last refresh did not work, so these are the last known values of today. In the circular size: **Old Tue**. |
| **No connection** | The server did not answer. Check the internet connection of the iPhone and whether Sammich runs. |
| **Server error** with a number | The server or a proxy in front of it has a problem. |
| **Unusable answer** | Something else answered, for example the login page of a public Wi-Fi. |
| **Paused until** with a time | There were too many failed attempts from your internet connection. The widget waits and then continues by itself. |
| **No values for today** | The last known values are from another day, so they are not shown. |
| **Token does not work**, **Token is not allowed** or **New token needed** | The token was revoked or has the wrong kind. The widget sends nothing more until you [enter a new one](#enter-a-new-token). |
| **Not set up** | Run the script in Scriptable and [connect it](#4-connect-it). |
| **Cannot read the token** or **Locked** | The iPhone did not give the token to the widget. Unlock it and wait for the next refresh. |

If a widget shows none of these texts but an error of Scriptable, check that you copied the whole script and that Scriptable is up to date.

## Enter a new token

1. [Create a token](#2-create-a-token).
2. Run the script in Scriptable and choose **Change connection**.
3. Check the address, enter the new token, and tap **Connect**.
4. Revoke the old token on the page `/tokens`.

The widget changes at its next refresh. If you have several Sammich widgets, all of them use the new token.

**If you lose the iPhone,** revoke its token on the page `/tokens` from another device.

## Update the script

The script never updates itself. To get a new version, replace the whole text of the script in Scriptable with the new one. The connection stays.

## Remove the widget

1. Run the script in Scriptable, choose **Remove everything**, and confirm with **Remove**. Do this before you delete the script or the app, because the Keychain can keep the token otherwise.
2. On the Home Screen, touch and hold the widget, tap **Remove Widget**, then **Remove**. On the Lock Screen, touch and hold, tap **Customize**, and remove it there.
3. Delete the script in Scriptable.
4. Revoke the token on the page `/tokens`.
