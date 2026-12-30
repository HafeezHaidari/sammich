# Report 018: iOS widget

The widget, its tests, the CI job and the guide are done. All criteria pass here except for one part of criterion 1: the new CI job has not run, because nothing was pushed. **Nothing was tested on an iPhone,** see the checklist.

## Changes

| File | Content |
|---|---|
| `clients/ios-widget/Sammich.js` | the script for Scriptable |
| `clients/ios-widget/tests/scriptable.js` | replacements for the globals of Scriptable. They run the real script and refuse everything that is not documented. |
| `clients/ios-widget/tests/scriptable-api.json` | the documented members, extracted from <https://scriptable.app/docs/> on 2026-12-30 |
| `clients/ios-widget/tests/helpers.js`, `*.test.js` | invented data and 221 tests |
| `.github/workflows/ci.yml` | new job `widget`, which `publish` needs |
| `docs/guides/ios-widget.md` | guide for users |
| `README.md` | one sentence with a link to the guide |

**How it stores things:** the Keychain has two entries, the connection (`id`, address, token) and the hold after a 401, 403 or 429. The hold and the last answer carry the `id` of their connection. So a widget that is still running cannot stop a new token, and values of another server are never shown.

## What each size shows

A normal day, new and without a connection. `[66%]` stands for a bar or ring.

| Size | New | Old |
|---|---|---|
| `small` | 750 / kcal left / [66%] / Protein 51.5 g left / Carbs 160 g eaten / Fat 21.8 g left / As of Tue 18:42 | the same with "Old: Tue 18:42" |
| `medium` | 750 / kcal left / [66%] / 1,450 of 2,200 kcal eaten / Protein 51.5 g left / [66%] / Carbs 160 g eaten / Fat 21.8 g left / [69%] / As of Tue 18:42 | the same with "Old: Tue 18:42 · No connection" |
| `accessoryCircular` | ring [66%] with Tue / 750 / left | ring [66%] with Old Tue / 750 / left |
| `accessoryRectangular` | 750 kcal left / [66%] / Protein 51.5 g left / As of Tue 18:42 | the same with "Old: Tue 18:42" |
| `accessoryInline` | 750 kcal left · Tue 18:42 | Old: 750 kcal left · Tue 18:42 |

Instead of "No connection", `medium` can say "Server error 500", "Unusable answer" or "Paused until Tue 18:52".

States without values:

| State | `small` and `medium` | Rectangular | Circular | Inline, after "Sammich: " |
|---|---|---|---|---|
| Not set up | Not set up / Open Scriptable and run this script. | Not set up / Run this script in Scriptable. | Not / set up | not set up |
| 401 | Token does not work / Create a new token. Then run this script in Scriptable and choose Change connection. | Token does not work / Enter a new one in Scriptable. | New / token / needed | new token needed |
| 403 | Token is not allowed / Create one of the kind WIDGET. Then run this script in Scriptable and choose Change connection. | Token is not allowed / Enter one of the kind WIDGET. | New / token / needed | new token needed |
| No values of today | No values for today / No connection. The widget tries again by itself. (or another reason) | No values for today / No connection. | No / values | no values for today |
| Keychain not readable | Cannot read the token / Unlock the iPhone and wait for the next refresh. | Cannot read the token / Unlock the iPhone and wait. | Locked | locked |

### Against a real server

The script ran unchanged against a throwaway stack. Only `Request` was replaced, by real requests to the local address. The meal and the targets were invented.

| | Valid token | Revoked token |
|---|---|---|
| `small` | 750 / kcal left / [66%] / Protein 51.5 g left / Carbs 160 g eaten / Fat 21.8 g left / As of Wed 15:58 | Token does not work / Create a new token. Then run this script in Scriptable and choose Change connection. |
| `medium` | 750 / kcal left / [66%] / 1,450 of 2,200 kcal eaten / Protein 51.5 g left / [66%] / Carbs 160 g eaten / Fat 21.8 g left / [69%] / As of Wed 15:58 | the same as `small` |
| `accessoryCircular` | [66%] Wed / 750 / left | New / token / needed |
| `accessoryRectangular` | 750 kcal left / [66%] / Protein 51.5 g left / As of Wed 15:58 | Token does not work / Enter a new one in Scriptable. |
| `accessoryInline` | 750 kcal left · Wed 15:58 | Sammich: new token needed |

The widget ran 15 times with the revoked token. The app logs only a block, not a single failure. So the run was repeated with the access log of Tomcat turned on, as in `docs/guides/test-with-claude.md`:

```text
14 access method=GET path=/api/v1/summary/today status=200
 1 access method=GET path=/api/v1/summary/today status=401
 1 access method=GET path=/api/v1/summary/today status=403
```

The 403 comes from entering a `CLAUDE` token in the setup, which was refused with the right message. There was no line "Blocked". After a new token was entered, the values were back.

## Used functions of Scriptable

All pages are below `https://scriptable.app/docs/reference/`.

| Page | Used |
|---|---|
| `alert/` | `new Alert`, `title`, `message`, `addAction`, `addCancelAction`, `addDestructiveAction`, `addTextField`, `addSecureTextField`, `textFieldValue`, `presentAlert` |
| `color/` | `new Color`, `dynamic`, `white` |
| `config/` | `runsInWidget`, `widgetFamily` |
| `device/` | `preferredLanguages` |
| `filemanager/` | `local`, `libraryDirectory`, `joinPath`, `fileExists`, `readString`, `writeString`, `remove` |
| `font/` | `systemFont`, `boldSystemFont` |
| `keychain/` | `contains`, `get`, `set`, `remove` |
| `listwidget/` | `new ListWidget`, `addText`, `addStack`, `addSpacer`, `addProgress`, `setPadding`, `backgroundColor`, `addAccessoryWidgetBackground`, `refreshAfterDate`, `url`, `presentSmall`, `presentMedium`, `presentAccessoryCircular`, `presentAccessoryRectangular`, `presentAccessoryInline` |
| `request/` | `new Request`, `headers`, `timeoutInterval`, `onRedirect`, `loadString`, `response` |
| `script/` | `setWidget`, `complete` |
| `size/` | `new Size` |
| `textfield/` | `setURLKeyboard` |
| `uuid/` | `string` |
| `widgetstack/` | `addText`, `addStack`, `addSpacer`, `addProgress`, `size`, `spacing`, `setPadding`, `layoutVertically`, `centerAlignContent` |
| `widgettext/` | `font`, `textColor`, `lineLimit`, `minimumScaleFactor` |

## Test output

Node 24.24.0, nothing installed for the tests.

```text
node --test (in clients/ios-widget)
  ℹ tests 221
  ℹ pass 221
  ℹ fail 0
  ℹ skipped 0
The same with TZ=Pacific/Auckland, America/New_York and UTC: pass 221, fail 0
actionlint: exit code 0, no output
```

The backend and the dashboard did not change, so their tests were not run.

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | **partly** | Passes locally with `node --test`, without installing anything. The CI job has the same command, but has not run. |
| 2 | pass | `requests.test.js`, all rows for all five sizes. Every run starts without memory, so each is also a restart. Ten more runs after 401 and 403 send nothing. Ten forms of `Retry-After`. |
| 3 | pass | `requests.test.js`: a redirect leads to one request, to the saved address only. A second test removes the protection from the script and then sees the token at the other server. |
| 4 | pass | `last-answer.test.js`: device in Berlin, Kiritimati and Pago Pago, 1 ms before midnight, at midnight and later, an answer that arrives after midnight, 14 kinds of damaged files, storage that throws |
| 5 | pass | `token.test.js` searches everything given to the replacements, files and other entries, for 9 answers in all sizes and in the setup. The invented errors contain the token. Four scripts with a mistake built in are noticed. |
| 6 | pass | `setup.test.js`: 22 refused and 8 accepted addresses, 5 refused tokens, 8 failed answers, each with and without an existing connection |
| 7 | pass | `sizes.test.js`: six cases for five sizes, with the complete text |
| 8 | pass | `refresh-time.test.js`: both changes of the clock in Berlin, and Santiago, where the clock changes at midnight |
| 9 | pass | The replacements refuse unknown members, which `documentation.test.js` checks with eight examples. It also reads the script for members of globals in lines that no test runs. |
| 10 | pass | See "Against a real server". The failed attempt is in the access log, because the app does not log single failures. |
| 11 | pass, with gaps | Buttons are named as in Apple's article 118610 and Scriptable's "Your first widget". Steps that no documentation names are listed below. |
| 12 | pass | `actionlint`, exit code 0 |

**Not checked on a device**, only taken from documentation or assumed:

- Scriptable's documentation does not name the buttons for creating, running or deleting a script. The guide describes these steps without names.
- Apple's article does not describe how to choose the script for a widget on the Lock Screen, nor how to select the line above the clock. The guide says what should work.
- The layout. The longest texts were measured with the system font on a Mac: normal values fit almost without scaling, and five digits get smaller but should not be cut off.

## Checklist for the iPhone

Follow the guide, then:

| # | Do this | Expected |
|---|---|---|
| 1 | Run the script and enter your address with `http://` | refused with a reason |
| 2 | Enter the right address and a token of the kind `WIDGET` | "Connected". This also shows that iOS sends the `Authorization` header. |
| 3 | Run it again and open every size under **Preview** | nothing is cut off, ring and bars are visible, numbers equal the dashboard |
| 4 | Add small, medium and all three Lock Screen sizes, in light and dark mode | readable, and the script can be chosen for each |
| 5 | Lock the iPhone for an hour, then look without unlocking | values, not "Locked" |
| 6 | Tap the small widget | the dashboard opens. Note whether in Safari or the installed app. |
| 7 | Log a meal and wait | new values and a new time. Note how long it takes. |
| 8 | Turn on Airplane Mode, turn off Wi-Fi, and open the medium preview | "Old: … · No connection" |
| 9 | Revoke the token and open two previews, then connect with a new token | "Token does not work" twice, then values |
| 10 | Look at the Lock Screen after midnight before opening anything | values of today, or yesterday's weekday next to the old ones |

## Deviations

- **The setup also waits after a 429.** Even a valid new token must wait for `Retry-After` if the address is the same, although the server would accept it. The contract says that nothing is sent. "Remove everything" ends the wait.
- **403 has its own text,** because a new token of the same kind would not help. It stops requests like a 401.
- **The circular size shows the weekday, not the time.** There is no space for more, but values that stay over midnight can still be recognized.
- **An answer with 200 that is not a day summary** counts as "anything else", for example the login page of a Wi-Fi. The setup does not save it either.
- **A new answer is also not shown if its date is not today,** for example if it arrives just after midnight.
- **Times are in the timezone of the server,** like in the dashboard. Only the end of a wait is in that of the iPhone if no answer is known.
- **If the stop after a 401 or 403 cannot be saved, the connection is removed,** so that the token is not sent again.
- **A token must start with `sammich_`.** This refuses wrong text from the clipboard without a failed attempt.
- **A failed setup does not keep the token in the form.** It must be pasted again.
- **The replacements can run a changed script,** used only to prove that tests notice mistakes. All other tests run the real file.

## Open problems

- **Several widgets that refresh at the same moment** can each send a revoked token once, before the first one has saved the stop. Only ten or more would cause a block.
- **What the documentation of Scriptable leaves open:** whether the Keychain can be read while the iPhone is locked, what `response` contains after a stopped redirect, and whether iOS always keeps the `Authorization` header. The checklist covers the first and the last.
- **`timeoutInterval` counts time without data,** so a very slow answer can take longer than 10 seconds.
- **Keychain of Scriptable:** the documentation does not say that scripts are separated from each other. The guide warns about it.
- **The guide links to `Sammich.js` on the branch `main` and to the page `/tokens`.** They work only after this task and task 019 are merged and published.
- **Tapping probably opens Safari,** which may need a second login. Already in `STATUS.md`.
- `docs/INDEX.md` and `docs/STATUS.md` were not in scope and do not mention the guide yet.
- The build left 1.8 MB of copied sources in Docker's shared build cache. The stack, its volume and its image are removed.
