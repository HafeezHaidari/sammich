# Report 024: Quick logging from the phone

The guide, the scripts for Android and their tests are done. The shortcuts for the iPhone were built and run in Apple's simulator with iOS 26.3. **Nothing was tried on a real iPhone or a real Android phone,** see the checklists. The new CI steps have not run on GitHub, because nothing was pushed.

**The most important finding:** the usual way to ask for an amount on the iPhone logs wrong amounts. With the language English and the region Germany, "Ask for Input" of the type Number read `1,5` as 15, before any request was sent. The guide therefore asks for text and checks it.

## Changes

| File | Content |
|---|---|
| `docs/guides/quick-logging.md` | the guide for both phones |
| `clients/android-http-shortcuts/shared.js` | all logic, pasted once into "Global Scripting" |
| `clients/android-http-shortcuts/log-product.js`, `fixed-meal.js`, `today.js`, `product-id.js` | one short script per shortcut |
| `clients/android-http-shortcuts/tests/http-shortcuts.js` | imitation of the eight functions of the app that are used, each with a link to its documentation |
| `clients/android-http-shortcuts/tests/helpers.js`, `*.test.js` | invented data and 132 tests |
| `clients/ios-shortcuts/tests/requests.test.js` | 30 tests that read the texts and patterns of the guide |
| `.github/workflows/ci.yml` | two steps in the job `widget` |
| `README.md` | one line with a link to the guide |

## Requests

All were sent to a throwaway stack with a token of the kind `SHORTCUT`, unless another one is named. The texts of the meals came from the guide itself.

| Request | Case | Status |
|---|---|---|
| `GET /products?limit=20` | list of products | 200 |
| `GET /summary/today` | what is left | 200 |
| `POST /meals` | text of the meal from the guide | 201 |
| `POST /meals` | the same request again, with the same key | 200, `replayed` |
| `POST /meals` | same key, other amount | 409 `IDEMPOTENCY_CONFLICT` |
| `POST /meals` | same meal, new key | 201, `possibleDuplicateOf` is set |
| `POST /meals` | fixed meal from the guide, two products | 201 |
| `POST /meals` | amount `"250"` as text | 400, `items[0].amount must be a number` |
| `POST /meals` | amount `1,5` | 400, not valid JSON |
| `POST /meals` | amount `0`, `99999` | 400 |
| `POST /meals` | ID not replaced, unknown product | 400 |
| `GET /products`, `POST /meals` | token of the kind `WIDGET` | 403 |
| `GET /products`, `POST /meals` | wrong token | 401 |
| the same after 10 failures | | 429 with `Retry-After` |
| `GET /days/{date}`, `DELETE /entries/{id}` | not allowed for this kind | 403 |

### Android scripts against the stack

The five files ran unchanged. Only `sendHttpRequest` was replaced by real requests.

| Shortcut | Status | Shown |
|---|---|---|
| Today | 200 | Today / kcal: 1794 left / Protein: 61.9 g over / Carbs: 30 g eaten / Fat: 68.2 g left |
| Log a product, `1,5` | 200, 201 | Logged / … |
| Log a product, in ml | 200, 201 | Logged / … |
| the same again | 200, 201 | Logged twice? / … / what is left |
| Product ID | 200 | Copied |
| Fixed meal | 201 | Logged / … |
| Fixed meal with an unknown product | 400 | Not accepted / Nothing was logged. / items[0].productId: is not a known product |
| Fixed meal with 10001 g | 400 | Not accepted / Nothing was logged. / items[0].amount: must be at most 10000 g or ml |
| `WIDGET` token | 403 | Token is not allowed / … |
| wrong token | 401 | Token does not work / … |
| wrong token, blocked | 429 | Too many failed attempts / Nothing was logged. / Wait 1 minute, then check the token. |

### iPhone shortcuts in the simulator

A temporary simulator without an Apple account, language English, region Germany. A small proxy between it and the stack recorded the requests and imitated failures. "Imitated" means that the proxy gave the answer, all others are from the real server.

| Case | Requests | Shown |
|---|---|---|
| Log a product, `2,5` | `GET` 200, `POST` 201 with `"amount": 2.5` | Logged, with left, over and eaten |
| Log a product, `1.000` | `GET` 200 | Amount not clear |
| Cancel in the list, cancel at the amount | `GET` 200 each | nothing |
| Product ID | `GET` 200 | Copied. The right ID was on the clipboard. |
| Fixed meal | `POST` 201 | Logged |
| the same again | `POST` 201 | Logged twice? |
| amount in quotation marks, amount `1,5`, ID not replaced | `POST` 400 each | Stopped, `VALIDATION_FAILED` |
| wrong token | 401 | Stopped, `UNAUTHORIZED` |
| `WIDGET` token | `POST` 403 | Stopped, `FORBIDDEN` |
| wrong token, blocked | `POST` 429 | Stopped, `RATE_LIMITED` |
| 500 (imitated) | `GET`, `POST` | Stopped, `INTERNAL_ERROR` |
| empty list (imitated) | `GET` 200 | No products |
| other JSON (imitated) | `POST` 200 | Not clear |
| web page with 200 or 502 (imitated) | `POST` | the error "Conversion Error" of Shortcuts, and the notification |
| no answer (imitated) | one `POST` | "The network connection was lost.", and the notification |

No run sent more than one `POST`.

## Test output

Node 24.24.0, nothing installed for the tests.

```text
clients/android-http-shortcuts  tests 132  pass 132  fail 0  skipped 0
clients/ios-shortcuts           tests 30   pass 30   fail 0  skipped 0
clients/ios-widget              tests 221  pass 221  fail 0  skipped 0
The same with TZ=Pacific/Auckland and America/New_York: all pass
rhysd/actionlint 1.7.12: exit code 0, no output
```

The backend and the dashboard did not change, so their tests were not run.

## Acceptance criteria

| # | Result | How it was checked |
|---|---|---|
| 1 | pass | See "Requests". |
| 2 | pass | `normal.test.js` and `errors.test.js` have every listed case. The links are in `DOCUMENTATION` of `http-shortcuts.js`. |
| 3 | pass | Android: tests for each dialog. iPhone: both dialogs in the simulator. |
| 4 | pass | `safety.test.js`: 100 runs, 100 keys, one `POST` each. `errors.test.js`: one `POST` for each of 16 answers. |
| 5 | pass, with a note | `safety.test.js` searches everything given to the functions, for 10 kinds of answers. Three changed scripts prove that the search notices mistakes. **Note:** the questions name the product, because the user has to know what is asked. The result after logging names no product and no amount. |
| 6 | pass, with a deviation | The JSON is sent as text, not with the fields of the action, see "Deviations". The simulator sent it and got 201. An amount in quotation marks gets 400. The guide warns at step 26, below step 34 and at the fixed meal. |
| 7 | pass | Table "What the texts mean". The start of the guide says what was tested where. |
| 8 | pass, with gaps | See "Not confirmed". |
| 9 | pass | See "Checklists". |
| 10 | pass | `requests.test.js` for addresses, tokens and IDs. A script checked all links and anchors. |
| 11 | pass, only locally | `actionlint`. The steps have not run on GitHub. |

A script also compared the guide with the shortcut that ran in the simulator: the same 67 actions in the same order, and the same texts and patterns.

## Checklists

Use a product and amounts that you can delete afterwards in the dashboard.

### iPhone

| # | Do this | Expected |
|---|---|---|
| 1 | Note the iOS version and the language. Build "Product ID" with the guide. | Every action has the name from the table. Note those that differ. |
| 2 | Run it and allow what is asked | a list with your products |
| 3 | Choose one and paste into a note | an ID with 36 characters |
| 4 | Build "Log a product" and run it. Close the list without choosing. | nothing new in the dashboard |
| 5 | Run it, choose a product, enter `1,5` | "Logged". The dashboard shows 1.5 g or ml, **not 15**. |
| 6 | Run it with the same product and `1,5` again | "Logged twice?", and two entries in the dashboard |
| 7 | Run it and enter `1.000` | "Amount not clear", nothing new in the dashboard |
| 8 | Build a fixed meal and add it to the Home Screen | an icon with its name |
| 9 | Tap the icon | "Logged", with the same values as the dashboard |
| 10 | Turn on Airplane Mode, turn off Wi-Fi, and tap the icon | the notification "Sending the meal" and an error of the iPhone, nothing new in the dashboard |
| 11 | Go online again. Change one letter of the token in the fixed meal and tap the icon **once**. | "Stopped", `UNAUTHORIZED` |
| 12 | Correct the token and tap the icon | "Logged" |
| 13 | Delete all test entries in the dashboard | the values are as before |

### Android

| # | Do this | Expected |
|---|---|---|
| 1 | Install HTTP Shortcuts and note its version and the language | 4.10.0 or newer |
| 2 | Create both variables with the guide | both options for the token exist |
| 3 | Paste `shared.js` into "Global Scripting" and create "Today" | no error when saving |
| 4 | Run "Today" | the same values as in the dashboard, one line for each |
| 5 | Create "Log a product", run it and go back without choosing | no message, nothing new in the dashboard |
| 6 | Run it, choose a product, enter `1,5` | "Logged". The dashboard shows 1.5 g or ml. |
| 7 | Run it with the same product and `1,5` again | "Logged twice?", and two entries |
| 8 | Run it and enter `1.000` | the question again with a hint. Go back: nothing is logged. |
| 9 | Run "Product ID" and paste into a note | an ID with 36 characters |
| 10 | Create a fixed meal and place it on the home screen | an icon with its name |
| 11 | Tap the icon | "Logged" |
| 12 | Turn on Airplane Mode, turn off Wi-Fi, and tap the icon | "No answer", nothing new in the dashboard |
| 13 | Go online again. Change one letter of the variable `sammich_token` and tap the icon **once**. | "Token does not work" |
| 14 | Correct it. Export the shortcuts to a file and search in it for `sammich_` followed by your token. | the token is not in the file |
| 15 | Delete the file and all test entries in the dashboard | the values are as before |

## Not tested

- **Real phones,** see above. Also not iOS 27 or versions before 26, and not the app HTTP Shortcuts itself.
- **Building with the fingers:** the actions were stored directly in the simulator. The editor then showed them with the names and values of the guide. Adding them one after the other and inserting results was not done completely.
- **HTTPS:** the simulator spoke HTTP to this computer.
- **Purely German or French settings.** Only English with the region Germany was used. The check of the amount does not depend on it.
- **Running from the Home Screen or a locked iPhone.** The button "Add to Home Screen" was seen, not used.

## Not confirmed

No official page names these. The names for the iPhone were seen in iOS 26.3.

- **iPhone:** the actions "Match Text", "Replace Text", "Format Date", "Random Number", "Copy to Clipboard", "Get Dictionary from Input" with their options, and the labels "Method", "Headers", "Add new header", "File", "Default Answer", "Allow Multiple Lines", "Play Sound". Apple's guide calls "Stop This Shortcut" "Stop Shortcut".
- **iPhone:** that "Get Contents of URL" gives no status code. Apple describes none, so the shortcuts use `code` of the answer.
- **Android:** "Place on Home Screen", from the texts in the source code of the app. The website only says that the menu opens with a long press.
- **Android:** that dialogs replace `{{name}}` with the value of a variable, and that `prompt` shows its text without HTML. Both are from the source code. The scripts are safe in both cases.
- **Android:** whether the Event History contains requests of scripts. The website says that secret variables are not shown there.

## For the architecture document

- **Errors of REST have `detail`, not `message`.** The example under "Errors" shows `message`, but the server answers `{"detail": "…", "status": 400, "title": "…", "code": "…", "errors": […]}`. The scripts use what the server sends.
- **A section "Quick logging":** the two ways, and that all logic for Android is in `shared.js`. One `POST` per tap, a new key per tap, no repeating, nothing after a 401 or 403 in the same run.
- **Amounts:** the rule for forms (comma or point, at most two decimals, no separator for thousands) also applies to the scripts and shortcuts. Asking for a number on the iPhone is not safe.
- **A test reads the guide.** Changes in `quick-logging.md` can break `clients/ios-shortcuts`.

## Deviations

- **The iPhone sends the JSON as text** (Request Body "File"), not with the fields of the action. The number would otherwise pass through the settings of the iPhone, which made 15 out of `1,5`. It is also easier to paste than to build.
- **Two notes instead of one text after a lost answer on the iPhone.** Shortcuts cannot react to an error. So the notification "Sending the meal" comes before every meal and says what to do if an error follows. It can cover the title "Logged" for some seconds.
- **Android asks with `prompt`, not `promptNumber`.** The latter returns a number, so `1.000` would become 1. The price is the keyboard for text.
- **A fourth shortcut, "Product ID",** on both phones, to get the ID without a computer.
- **On the iPhone, a block always says 15 minutes,** because Shortcuts does not give the header `Retry-After`. Android shows the real time.
- **After a 401 or 403, only the current run stops.** The next tap sends a request again. The texts say not to tap before the token is changed.
- **Units:** the iPhone shows no "g" after protein, carbs and fat. The guide says so.
- **The app's public source code was read** besides its documentation, to find out how amounts and placeholders behave.
- **`actionlint` ran as the Docker image that earlier tasks used.** It was removed afterwards.

## Open problems

- **CI does not run if only the guide changes,** because of `paths-ignore` for `docs/**`. Then the 30 tests of the guide run only with the next other change. A decision for the overseer.
- **Phones can repeat a request on their own.** After a lost connection, the simulator sent the `GET` three times, but the `POST` only once. The network library of HTTP Shortcuts may also repeat. The key prevents a second meal. A 401 is an answer and is not repeated.
- **Building 57 steps by hand is long.** An importable file would need signing, which `DECISIONS.md` excludes.
- **The links to the scripts** work only after the branch is merged and published.
- **The invented token of the throwaway stack appeared in the output of my tools,** because the editor of the simulator showed it. It is in no file, and the stack is deleted.
- `docs/INDEX.md` and `docs/STATUS.md` were not in scope and do not mention the guide yet.
