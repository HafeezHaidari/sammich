# Log repeated meals from your phone

With a few taps, you log a product or a whole meal that you eat often, without asking an AI app. Afterwards you see what is left today.

- **iPhone:** you build the shortcuts yourself in Apple's app Shortcuts. The first one takes about 30 minutes, the others are copies of it.
- **Android:** you paste ready scripts into the free app HTTP Shortcuts. This takes about 15 minutes.

You need Sammich with a public address that starts with `https://`, see [Install Sammich on your own machine](self-hosting.md), and at least one product. New products are saved with your AI app, see [Connect an AI app](connect-ai-apps.md).

**What was tested:** the shortcuts for the iPhone ran in Apple's simulator with iOS 26.3, not on a real iPhone. The scripts for Android ran against a real server, but not on an Android phone.

- [Create a token](#create-a-token)
- [iPhone](#iphone)
- [Android](#android)
- [What the texts mean](#what-the-texts-mean)
- [Enter a new token](#enter-a-new-token)

## Create a token

Each phone needs its own token of the kind `SHORTCUT`. It can log meals and read products and the current day, but it cannot change or delete anything. Treat it like a password. It is shown only once.

- **On the phone:** open the page `/tokens` of your dashboard, for example `https://sammich.example.com/tokens`. Create a token of the kind `SHORTCUT` with a name such as `iPhone shortcuts`, and copy it.
- **Or on the server,** in the folder `sammich`:

  ```bash
  ./sammich.sh token SHORTCUT "iPhone shortcuts"
  ```

  Then bring it to the phone in a safe way, for example with your password manager. Do not send it by e-mail or chat.

## iPhone

The names below are those of iOS 26 in English. In iOS 27, some buttons can look different. Older versions were not tested.

You build three shortcuts:

1. **Product ID** copies the ID of a product. You need it for fixed meals, and it is the first half of the next shortcut.
2. **Log a product** asks for a product and an amount, and logs it.
3. **Breakfast**, or any other name, logs a fixed meal with one tap.

### Where the token is, and who can read it

The token is written in the shortcut itself, as normal text.

- Everybody who can open the app Shortcuts on your unlocked iPhone can read it.
- If **iCloud Sync** is on under **Settings > Shortcuts**, the shortcuts are also on your other Apple devices.
- **A shared or exported shortcut contains the token.** Do not share these shortcuts, neither as a link nor as a file. If you want to give one to somebody, duplicate it first and replace the token in the copy with the word `TOKEN`.
- If somebody else got it, revoke it on the page `/tokens` and [enter a new one](#enter-a-new-token).

### How to read the tables

- **Add an action:** tap **Search Actions**, type the name from the column "Action", and tap it. Actions are added at the end. Hold and drag one to move it.
- **[5] means the result of step 5.** To insert it, tap the field, then **Select Variable** above the keyboard, and tap the blue result under the action of step 5. If a field already contains a wrong result, tap it, then **Clear**.
- **Repeat Item**, **Repeat Index**, **Repeat Results** and **Current Date** are inserted in the same way.
- **"Arrow"** means the small round arrow in an action. It shows more options.
- `Text like this` is typed or pasted exactly, with every space. Pasting is safer, because the keyboard can change quotation marks.
- **If** and **Repeat with Each** add their own end. Drag the indented steps between the two. Where the table has no **Otherwise**, leave it empty.

### Shortcut 1: Product ID

1. Open Shortcuts and tap **+**.
2. Tap the name at the top, then **Rename**, and enter `Product ID`.
3. Add these actions:

| Step | Action | What to enter |
|---|---|---|
| 1 | Text | The address of your server, such as `https://sammich.example.com`, without a slash at the end |
| 2 | Text | Your token, without spaces or empty lines |
| 3 | Text | The [texts for errors](#texts-for-errors) |
| 4 | Get Dictionary from Input | [3] |
| 5 | Get Contents of URL | [1] followed by `/api/v1/products?limit=20`. Arrow: **Method** `GET`. **Headers**, **Add new header**: `Authorization` on the left, and on the right `Bearer`, a space, and [2] |
| 6 | Get Dictionary Value | Get **Value** for `code` in [5] |
| 7 | If | [6] **has any value** |
| 8 | – inside: Get Dictionary Value | Get **Value** for [6] in [4] |
| 9 | – inside: Show Alert | [6], a new line, [8]. Arrow: **Title** `Stopped`, **Show Cancel Button** off |
| 10 | – inside: Stop This Shortcut | |
| | End If | |
| 11 | Get Dictionary Value | Get **Value** for `candidates` in [5] |
| 12 | If | [11] **does not have any value** |
| 13 | – inside: Show Alert | `There are no products yet. Save the first one with your AI app.` Arrow: **Title** `No products`, **Show Cancel Button** off |
| 14 | – inside: Stop This Shortcut | |
| | End If | |
| 15 | Repeat with Each | [11] |
| 16 | – inside: Get Dictionary Value | Get **Value** for `name` in **Repeat Item** |
| 17 | – inside: Get Dictionary Value | Get **Value** for `brand` in **Repeat Item** |
| 18 | – inside: Text | **Repeat Index**, then a point and a space, [16], a space, [17] |
| | End Repeat | |
| 19 | Choose from List | **Repeat Results**. Arrow: **Prompt** `Which product?` |
| 20 | Match Text | Match `^[0-9]+` in [19] |
| 21 | Get Item from List | Get **Item at Index** [20] from [11] |
| 22 | Get Dictionary Value | Get **Value** for `id` in [21] |
| 23 | Copy to Clipboard | [22] |
| 24 | Show Alert | `The ID of this product is on the clipboard.` Arrow: **Title** `Copied`, **Show Cancel Button** off |

The number at the start of each line leads back to the right product, also if two have the same name.

4. Tap the play button. The iPhone asks whether the shortcut may connect to your server and use the clipboard. Tap **Allow**.
5. Choose a product. The last text is "The ID of this product is on the clipboard."

Do not go on before this works. The next shortcuts are copies of this one.

#### Texts for errors

Copy all of it into step 3:

```json
{
  "UNAUTHORIZED": "The token does not work. Nothing was logged. Create a new token before you tap again.",
  "FORBIDDEN": "The token has the wrong kind. Nothing was logged. Create one of the kind SHORTCUT.",
  "RATE_LIMITED": "Too many failed attempts. Nothing was logged. Wait 15 minutes, then check the token.",
  "VALIDATION_FAILED": "The server refused the product or the amount. Nothing was logged.",
  "INTERNAL_ERROR": "The server has a problem. If you were logging, the meal may have been stored. Look at your dashboard before you tap again."
}
```

### Shortcut 2: Log a product

1. In the list of your shortcuts, touch and hold **Product ID** and tap **Duplicate**.
2. Open the copy and rename it to `Log a product`.
3. Delete steps 23 and 24 with the **x** on the right.
4. Add these actions after step 22:

| Step | Action | What to enter |
|---|---|---|
| 23 | Get Dictionary Value | Get **Value** for `name` in [21] |
| 24 | Get Dictionary Value | Get **Value** for `basis` in [21] |
| 25 | Get Dictionary Value | Get **Value** for `lastAmount` in [21] |
| 26 | Ask for Input | Ask for **Text** with `How many`, a space, [24], ` of `, [23], `?` Arrow: **Default Answer** [25], **Allow Multiple Lines** off |
| 27 | Replace Text | Replace `,` with `.` in [26] |
| 28 | Match Text | Match `^(0\|[1-9][0-9]{0,4})(\.[0-9]{1,2})?$` in [27]. Copy it from [below](#pattern-for-the-amount). |
| 29 | If | [28] **does not have any value** |
| 30 | – inside: Show Alert | `Nothing was logged. Enter only a number such as 250 or 1.5, without a separator for thousands.` Arrow: **Title** `Amount not clear`, **Show Cancel Button** off |
| 31 | – inside: Stop This Shortcut | |
| | End If | |
| 32 | Format Date | **Current Date**. Arrow: **Date Format** `Custom`, **Format String** `yyyyMMddHHmmssSSS` |
| 33 | Random Number | Between `100000` and `999999` |
| 34 | Text | The [meal](#text-of-the-meal) |
| 35 | Show Notification | `Error? The meal may be stored. Look at your dashboard before you tap again.` Arrow: **Title** `Sending the meal`, **Play Sound** off |
| 36 | Get Contents of URL | [1] followed by `/api/v1/meals`. Arrow: **Method** `POST`. **Headers**: `Authorization` with `Bearer`, a space, and [2], and a second one, `Content-Type` with `application/json`. **Request Body** `File`, **File** [34] |
| 37 | Get Dictionary Value | Get **Value** for `code` in [36] |
| 38 | If | [37] **has any value** |
| 39 | – inside: Get Dictionary Value | Get **Value** for [37] in [4] |
| 40 | – inside: Show Alert | [37], a new line, [39]. Arrow: **Title** `Stopped`, **Show Cancel Button** off |
| 41 | – inside: Stop This Shortcut | |
| | End If | |
| 42 | Get Dictionary Value | Get **Value** for `day` in [36] |
| 43 | If | [42] **does not have any value** |
| 44 | – inside: Show Alert | `Something else than Sammich answered. The meal may have been stored. Look at your dashboard before you tap again.` Arrow: **Title** `Not clear`, **Show Cancel Button** off |
| 45 | – inside: Stop This Shortcut | |
| | End If | |
| 46 | Get Dictionary Value | Get **Value** for `possibleDuplicateOf` in [36] |
| 47 | If | [46] **has any value** |
| 48 | – inside: Show Alert | `You logged the same less than 10 minutes ago. This meal was stored too. If that was a mistake, delete one of them in your dashboard.` Arrow: **Title** `Logged twice?`, **Show Cancel Button** off |
| | End If | |
| 49 | List | Four entries: `kcal`, `protein`, `carbs`, `fat` |
| 50 | Repeat with Each | [49] |
| 51 | – inside: Get Dictionary Value | Get **Value** for **Repeat Item** followed by `.remaining` in [42] |
| 52 | – inside: If | [51] **has any value** |
| 53 | –– inside: Text | **Repeat Item**, `: `, [51], ` left` |
| | – inside: Otherwise | |
| 54 | –– inside: Get Dictionary Value | Get **Value** for **Repeat Item** followed by `.consumed` in [42] |
| 55 | –– inside: Text | **Repeat Item**, `: `, [54], ` eaten` |
| | – inside: End If | |
| | End Repeat | |
| 56 | Replace Text | Replace `-([0-9.,]+) left` with `$1 over` in **Repeat Results**. Arrow: **Regular Expression** on |
| 57 | Show Alert | [56]. Arrow: **Title** `Logged`, **Show Cancel Button** off |

**In step 26, choose Text and not Number.** With some language settings, the iPhone reads `1,5` as 15 if the question asks for a number. Steps 27 and 28 make sure that a comma arrives correctly, and that an unclear amount such as `1.000` is refused.

5. Tap the play button and allow the connection and the notifications. **This logs a real meal.** Delete it in your dashboard if you do not want it.

#### Pattern for the amount

```text
^(0|[1-9][0-9]{0,4})(\.[0-9]{1,2})?$
```

#### Text of the meal

Paste this into step 34:

```json
{"idempotencyKey": "KEY", "items": [
  {"productId": "ID", "amount": AMOUNT}
]}
```

Then replace three words with results:

- `KEY` with [32], a hyphen, and [33]. This makes every tap unique.
- `ID` with [22]
- `AMOUNT` with [27]

**Keep the quotation marks around `KEY` and `ID`, and put none around `AMOUNT`.** The server refuses an amount in quotation marks.

### Shortcut 3: a fixed meal

1. Run **Product ID** for each product of the meal, and keep the IDs in a note.
2. Duplicate **Log a product** and name the copy after the meal, for example `Breakfast`.
3. Delete steps 5 to 31, from the first **Get Contents of URL** to the **End If** before **Format Date**.
4. Replace the text in step 34 with this one, with a line for each product:

```json
{"idempotencyKey": "KEY", "items": [
  {"productId": "FIRST ID", "amount": 250},
  {"productId": "SECOND ID", "amount": 1.5}
]}
```

- Replace `KEY` with [32], a hyphen, and [33], as before.
- Replace the other words with your IDs, and the numbers with your amounts in g or ml.
- **Write amounts without quotation marks and with a point:** `1.5`, not `"1.5"` and not `1,5`. The server refuses the others.
- There is a comma after every product except the last one.

5. Tap the play button and allow the connection and the notifications. This logs a real meal.

For another meal, duplicate this shortcut and change the name and the products.

### Put them on the Home Screen

1. Open the shortcut and tap the **i** at the bottom.
2. Tap **Add to Home Screen**, then **Add**.

To see what is left today without logging, [add the widget](ios-widget.md).

## Android

The guide belongs to version 4.10.0 of [HTTP Shortcuts](https://http-shortcuts.rmy.ch/), with its texts in English.

### Where the token is on Android

The token is in a global variable of the app HTTP Shortcuts, not in the scripts.

- Somebody who can use the app on your unlocked phone can also use the token, and could read it with a script of their own. The app can be locked in its settings.
- **A file made with Import / Export contains the token,** unless you exclude it as described in step 2. The same applies to automatic exports and to **Edit on Computer**, which sends your shortcuts to a server of the app's maker.
- Every script in the app can read it. Add only scripts that you trust.
- If somebody else got it, revoke it on the page `/tokens` and [enter a new one](#enter-a-new-token).

### 1. Install the app

Install HTTP Shortcuts from one of the sources on [its website](https://http-shortcuts.rmy.ch/).

### 2. Save the address and the token

1. In the main screen of the app, open the menu and tap **Global Variables**.
2. Add a **Static Variable** with the name `sammich_address`. Its value is the address of your server, such as `https://sammich.example.com`.
3. Add a second **Static Variable** with the name `sammich_token`. Its value is your token.
4. For `sammich_token`, turn on **Treat value as secret** and, at the bottom, **Exclude stored value from exports**. Save it.

The names must be exactly like this, in lower case.

### 3. Paste the shared script

1. Open [shared.js](https://github.com/HafeezHaidari/sammich/blob/main/clients/android-http-shortcuts/shared.js) and copy the whole text.
2. In the app, open the settings, then **Global Scripting**.
3. Paste the text and save it. If there is already another script, paste it below.

The app runs this text before each of your shortcuts. It only prepares functions for the next steps and sends nothing by itself.

### 4. Create the shortcuts

For each one, tap **+** in the main screen and choose **Scripting Shortcut**. Enter the name, open **Scripting**, paste the whole script, and save with the check mark.

| Name | Script | What it does |
|---|---|---|
| Log a product | [log-product.js](https://github.com/HafeezHaidari/sammich/blob/main/clients/android-http-shortcuts/log-product.js) | shows your products, the last logged ones first, asks for the amount, and logs it |
| Today | [today.js](https://github.com/HafeezHaidari/sammich/blob/main/clients/android-http-shortcuts/today.js) | shows what is left today |
| Product ID | [product-id.js](https://github.com/HafeezHaidari/sammich/blob/main/clients/android-http-shortcuts/product-id.js) | copies the ID of a product, for a fixed meal |

Start with **Today**, because it changes nothing. If it shows your values, the address and the token are right.

Amounts can have a comma or a point, such as `1,5` or `1.5`. An amount such as `1.000` is asked again, because it means different numbers in different languages.

### 5. Create a fixed meal

1. Run **Product ID** for each product of the meal, and keep the IDs in a note.
2. Create another **Scripting Shortcut**, for example `Breakfast`, and paste [fixed-meal.js](https://github.com/HafeezHaidari/sammich/blob/main/clients/android-http-shortcuts/fixed-meal.js).
3. Replace the texts in quotation marks with your IDs, and the numbers with your amounts in g or ml. Add or delete lines as you need.

Write amounts without quotation marks and with a point: `amount: 1.5`, not `amount: "1.5"` and not `amount: 1,5`.

One tap logs the meal at once, without a question.

### 6. Put them on the home screen

In the app, long-press a shortcut and tap **Place on Home Screen**.

## What the texts mean

"kcal: 750 left" and "protein: 5 over" compare with your target. Without a target, you see what you have eaten. Protein, carbs and fat are in g.

**A meal may have been stored although you saw an error.** Always look at your dashboard before you tap again in these cases, otherwise the meal is there twice.

| iPhone | Android | What it means | What to do |
|---|---|---|---|
| **Logged** | **Logged** | The meal is stored. | Nothing |
| **Logged twice?** | **Logged twice?** | The same meal was logged less than 10 minutes ago. This one is stored too. | If that was a mistake, delete one in the dashboard. |
| **No products** | **No products** | Your server has no products yet. | Save one with your AI app. |
| **Amount not clear** | the question again, with a hint | The amount was not a clear number. Nothing was logged. | Enter only digits, with at most two decimals. |
| **Stopped**, `VALIDATION_FAILED` | **Not accepted**, with the reason | The server refused the request. Nothing was logged. | Check the amount, which is at most 10000. In a fixed meal, check the IDs, quotation marks and commas. |
| **Stopped**, `UNAUTHORIZED` | **Token does not work** | The token was revoked or is not complete. Nothing was logged. | [Enter a new token](#enter-a-new-token). Do not tap again before that, because repeated attempts block the login. |
| **Stopped**, `FORBIDDEN` | **Token is not allowed** | The token has the wrong kind. Nothing was logged. | Create one of the kind `SHORTCUT`. |
| **Stopped**, `RATE_LIMITED` | **Too many failed attempts** | There were too many attempts with a wrong token or password. Nothing was logged. | Wait as long as the text says, on the iPhone 15 minutes. Then check the token. |
| **Stopped**, `INTERNAL_ERROR` | **Server error** with a number | Your server or a proxy in front of it has a problem. The meal may have been stored. | Look at your dashboard. |
| An error of the iPhone, such as **The network connection was lost** | **No answer** | No answer arrived. If you were logging, the meal may have been stored. | Check the internet connection, then look at your dashboard. |
| **Conversion Error** or **Not clear** | **Unusable answer** | Something else answered, for example the login page of a public Wi-Fi. If you were logging, the meal may have been stored. | Open a website in the browser, then look at your dashboard. |
| | **Check the address**, **Check the token** or **Check the script** | A value is missing or has the wrong form. Nothing was sent. | Correct it as the text says. |
| | An error that names `sammich` | The shared script is missing. | Repeat [step 3](#3-paste-the-shared-script). |
| | An error that names a variable | A global variable is missing or has another name. | Repeat [step 2](#2-save-the-address-and-the-token). |
| **Please choose a value for each parameter** or **No Key Provided** | | An action is not complete. | Tap **Show** and compare the action with the table. |

On the iPhone, the notification **Sending the meal** appears before every meal. Shortcuts cannot react to a lost connection, so this hint comes first. If **Logged** follows, ignore it.

No shortcut repeats a meal by itself. If a connection is lost, the phone can repeat a request, but with the same key, so the server stores the meal only once.

## Enter a new token

1. [Create a token](#create-a-token).
2. **iPhone:** replace the text of step 2 in each of your shortcuts. **Android:** change the variable `sammich_token` once.
3. Revoke the old token on the page `/tokens`.

**If you lose the phone,** revoke its token on the page `/tokens` from another device. The other phone keeps working, because it has its own.

## Remove everything

1. Delete the shortcuts. On Android, also delete both variables and the text in **Global Scripting**.
2. Revoke the token on the page `/tokens`.
