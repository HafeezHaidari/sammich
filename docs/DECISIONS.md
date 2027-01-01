# Decisions

Newest first within each section. Add a new entry instead of rewriting an old one; mark replaced entries as superseded.

## Open

None at the moment.

## 2026-12-29: Autonomous mode

- **The overseer decides, reviews and merges alone.** Requested by the user. The user passes prompts to workers and replies "NNN done". This replaces the earlier rule that merges need the user's approval.
- **The user is involved only for** spending money (including hosting), creating accounts, entering credentials, making the app reachable from the internet, making the repository public, deleting real data, and tests on the physical iPhone or in the Claude app.
- **Merges** need passing tests and every acceptance criterion met. They use `--no-ff`, so each task stays visible as one unit. `main` is never rewritten. Each completed milestone gets a tag `milestone-N`.
- **After two failed fixes for the same problem** the approach changes.
- **Through milestone 3, the worker uses a branch in the main checkout** (superseded: every worker now has its own worktree)**.** Only one worker runs at a time, so a worktree adds nothing. The overseer changes nothing while a task is running. Parallel workers later get their own worktrees.
- **Assumption: the user's Claude account offers request headers for custom connectors.** The official docs state this for all plans. It is checked together with the milestone 3 iPhone test instead of blocking work now. OAuth remains the fallback.
- **The repository stays local until CI needs GitHub** (superseded, see "GitHub")**.** Creating the repository there is a request to the user, and it starts private.

## 2027-01-01: Second design, and its features

The user has redesigned the dashboard in Google Stitch and wants the features in it too. Until then, only the look was adopted.

- **Dark is "Midnight Berry & Mint", light is "Daylight Oat & Matcha".** The main screens are identical to the first, and the second is the only complete light screen. The app follows the setting of the device, as before. The `light` colours of the design system are not used.
- **The look comes first and alone (032),** so that every new card is built in the new look and not twice.

| In the design | Decision |
|---|---|
| Search | the page of 031 |
| Water with goal, week and quick buttons | yes, for the dashboard and MCP |
| Weight with its change, and the line in the week | yes, `log_weight` was planned anyway |
| Burned kcal | yes, as context. In the design too, it does not change what remains (2,100 − 1,420 = 680). First entered by hand or by the AI app, later sent by the phone. |
| Week with calories, average protein, best day, days under target | yes, calculated by the server |
| Breakfast, lunch, snack, dinner with a filter | yes. Without a given type, the time decides. |
| Sugar, sodium, fibre | yes, and saturated fat. They are on EU labels (sodium as salt). |
| Vitamin C, iron, calcium, potassium | yes, but optional, because labels rarely have them. The card says for how many entries they are known. Without this, "34% iron" would look like a deficiency and only mean missing data. |
| Glycemic index | **no.** It is on no label, no free source has it for products, and it cannot be added up for a day. Any number would be invented. |
| Scan with the camera | yes, with a form to create a product. Safari has no barcode reader for websites, so it needs a library, which has to come from Sammich itself. |
| Voice | last, and only if a test on the iPhone works. Speech recognition of browsers sends the recording to Apple or Google. Until then, the microphone of the phone's keyboard does the same in the search field. |
| Greeting, name, round picture | yes, with the people. The picture is the first letter, without uploads. |
| Bell | **not now.** Sammich has nothing to report there. Reminders need a service of Apple or Google, and were not asked for. |
| E-mail, "Create an account", "Forgot password" | no. People log in with their name, the owner creates them and can set a new password. |
| "1.2M+ verified foods" | no, it is not true |
| Today, Meals, Progress | yes. Meals is the history, Progress is new, targets and tokens move to the menu of the person. Changes together with Progress. |

## 2026-12-31: Several people

- **Several people per installation, each with an own diary.** Requested by the user, because a household rarely has one person. It replaces "one user per installation". A second installation per person would work today, but needs twice the memory, address and care.
- **Products are shared.** A household buys the same food, and one person entering a label is enough. Everybody can correct a product. Entries keep their snapshot, so this changes nobody's diary. When and how much somebody ate stays personal.
- **The owner creates people. There is no registration.** The owner's password stays in `.env`, so an update needs no action and `create-token.sh` keeps working. The others get a password that is stored as a slow hash.
- **The owner cannot see other diaries in Sammich.** Whoever runs the server can still read the database and the backups. The guide has to say so.
- **In three tasks:** data per person without a visible change (030), then people and login with a name, then the dashboard for it. All of `V4` is in 030, also what the second one needs.

## 2026-12-31: Quick logging without setup

- **Repeated meals are logged in the dashboard.** The user built the shortcuts and found it far too long. The dashboard is already on the phone, is logged in, and needs nothing new on the server.
- **The shortcuts stay** for those who want Siri, a widget or automation. No more work goes into making them shorter by hand.
- **Later, if wanted:** meals of several products that are saved on the server, and one ready-made shortcut that asks for the address and token when it is added. macOS can sign such a file for everybody (`shortcuts sign --mode anyone`). Whether this needs an Apple account was not tried.

## 2026-12-31: Release

- **Repository and image become public with 1.0.0.** Decided by the user, after 029 is merged. Not earlier, so that the first visitor sees the finished README. The history stays as it is.
- **The first version is 1.0.0,** as soon as 029 is merged. The checks that need the user's phone do not hold it back, because the README says what was not tested.
- **A tag is only published if it matches the version in the code,** so that the image, the MCP server and the `User-Agent` name the same version.

## 2026-12-31: Token usage

- **Workers read only what their task names.** Requested by the user. Before, every worker read all of the architecture, the decisions and the status, about 1,300 lines, for tasks that needed a few sections. The rules are in `OVERSEER.md`, "Token usage", and in `CLAUDE.md`.
- **A worker stops after two failed attempts at the same problem,** and the overseer decides about another way. Reports have at most 30 lines. Finished tasks and reports stay as they are.
- **Sonnet is the default for workers.** 028 is an exception, because it handles hostile answers from the internet.

## 2026-12-31: Barcode lookup

- **A tool that suggests, and `save_product` that saves.** Anybody can edit Open Food Facts, so the user compares the values with the package first. It also keeps one way to save a product.
- **Only through MCP.** Neither the dashboard nor quick logging creates products, so a REST endpoint would have no user.
- **Barcodes are not stored.** A saved product is found by its name. A column would need a migration and a change of `save_product`, and only saves a second lookup. It can follow if it is missed.
- **Version 3.6 of the API, pinned in the path.** Version 2 is deprecated. The new structure also tells values of the package from those that were estimated from the ingredients. Its makers say that version 3 still changes, so a change can make the lookup `UNAVAILABLE`, but it cannot damage anything.
- **The check digit is checked.** AI apps read barcodes from photos, and one wrong digit often is another real product. UPC-E with its other check digit is not supported.
- **The `User-Agent` has no address for contact,** although Open Food Facts asks for one. There is no public one yet, and the user's own must not be sent. It stays that way after the release: the address of the repository has the name of the user's account, and every installation would send it. The lookup works without it.

## 2026-12-31: Test on the four platforms

- **027 was merged without Android and Safari on the Mac.** The task allowed "not possible" with a reason. Every image of Android with a usable Chrome needs a licence that was not accepted on the computer, and accepting it is up to the user. Safari would have needed changes of the user's keychain and settings.
- **Three small problems stay:** the page is scrolled by about 60 px after turning an iPhone back, its keyboard first covers a part of the login, and Chromium loses the last seconds of its storage if it is killed. None of them blocks anything.

## 2026-12-30: GitHub

- **Private repository `HafeezHaidari/sammich`**, approved by the user. The overseer pushes `main` and milestone tags; workers never push. Making it public remains the user's decision.
- **The overseer pushes a task branch when CI has to check it before the merge.**
- **Images are published only for `v*` tags**, not for every push to `main`. Nothing needs them before milestone 4, and it keeps storage and minutes low.

## 2026-12-30: Hosting

- **A device at home, reachable through Tailscale Funnel.** Decided by the user for the own installation. It costs nothing per month, needs no open port at the router, and the connection is decrypted only on the device itself.
- **An own domain is not needed.** Funnel supports only names below `ts.net`. The address is entered once per client, so its name matters little. If a nicer address is wanted later, only `SAMMICH_PUBLIC_URL`, the proxy settings and the addresses in the clients change.
- **Funnel is officially a beta.** Clients depend only on an HTTPS address, so another tunnel or proxy can replace it.
- **The test with Claude runs on the permanent installation, not on a computer for development.** On 2026-12-30, Cloudflare handed out temporary addresses without publishing them in DNS, not even for its own test page. On macOS, Funnel needs the command-line variant of Tailscale. The test on the device also covers a part of milestone 4.

## 2026-12-30: Deployment

- **The setup is universal and knows nothing about the user's own device.** Requested by the user, because Sammich is meant for every self-hoster. Before, the deployment task was going to be written for one device.
- **Tailscale runs as a container next to the app.** The host then needs only Docker, and the setup is the same everywhere. It works without extra rights.
- **Funnel is recommended, not required.** Caddy, nginx, Traefik and Cloudflare Tunnel are documented with their settings.
- **`deploy/` has its own Compose file.** Users should not need the source code. A script compares it with the one for development.
- **While the repository is private, images are sent over SSH.** Nobody else can download them yet. Publishing them is the user's decision, together with making the repository public.
- **Backups are plain dumps in a folder.** Every storage works with that, and another computer can fetch them. They are not encrypted, which the guide says.

Settled during task 015:

- **Tailscale 1.106.6**, because 1.106.7 has no container image and the tag `stable` still points to 1.104.7.
- **`TS_BOOT_TIMEOUT` is set, although the documentation does not list it.** Without it, the container stops after 60 seconds without a login, and every restart shows a new link.
- **Tailscale keeps the right `DAC_OVERRIDE`**, otherwise it could not read an auth key with mode 600.
- **The backup folder has a mark.** Without it, a missing drive would lead to backups on the wrong disk.
- **`deploy/create-token.sh` is a copy** of `scripts/create-token.sh`, because `deploy/` must work alone. A script compares both.

## 2026-12-30: Handover

- **`scripts/claude-test.sh` and `compose.claude-test.yaml` were removed.** They opened a Cloudflare Quick Tunnel, which never worked, and the test now runs on the real installation. The part that records what Claude sends is in `guides/test-with-claude.md`. The old files are in the tag `pre-cleanup`.
- **The `Dockerfile` is in the root**, because the image contains the backend and the dashboard.

## 2026-12-30: Second handover

- **Details of the user's installation are only in `local/INSTANCE.md`,** which Git ignores. Requested by the user. They were removed from this file and others, which is why some entries here are shorter than they were. The history was not rewritten; the local file lists the old places.
- **Activity data is planned for after v1, together with `log_weight`.** Requested by the user. The phone pushes the totals of a day with a write-only token, a repeated sync replaces them, and activity never changes targets or what remains. So `log_weight` and the comparison of the weight trend with the intake move from milestone 7 to after v1.
- **020 was merged, 021 was not.** The contract allowed an app 5 redirect addresses. Google names 6 for Gemini on [its page](https://developers.google.com/connected-apps/mcp/oauth), so criterion 4 failed. The mistake was in the contract, not in the work. The migration of 021 contains this limit and could not be edited after a merge.
- **An app can register up to 10 addresses,** and **the oldest waiting app makes room** when 100 are waiting. Refusing new ones let a stranger block all new connections for a day with 100 registrations from 10 addresses.
- **The tag of this cleanup is `pre-cleanup-2`,** because `pre-cleanup` is the state before the first one. A tag that was pushed is not moved.

## 2026-12-30: Third handover

- **The correction of 021 is a task of its own, 022,** on the same branch and in the same worktree, because the migration must be right before the merge.
- **If all 100 waiting apps are in use, the 503 says 10 minutes instead of a day.** By then, their requests have ended, so space is free again.
- **An app that is removed while it asks counts as unknown.** Replacing waiting apps makes this possible at any time. Before, it could only happen at the end of their day.
- **No wildcards in redirect addresses.** Google's page writes the six addresses of Gemini with `*` at the end. A [report of a user](https://discuss.ai.google.dev/t/gemini-app-spark-custom-apps-mcp-oauth-never-exchanges-the-code-cannot-complete-request-on-oauth-redirect-googleusercontent-com/186405) shows a complete address in use, and exact comparison is what the standard demands.
- **Gemini is not promised.** In the same report, the server accepted all six addresses, but Gemini never exchanged the code.

## 2026-12-31: Installation and offline use

- **Offline, only the last day of the today screen is shown.** That is what the owner opens the app for. Every other page would need more health data on the device.
- **The day is stored readable on the device.** A key next to it would protect nothing. It is one day, and disappears with the logout. A lost phone keeps it until it reaches Sammich again after its session was revoked.
- **It is shown after a failure and not while loading.** Otherwise, every start would first show old values.
- **No changes while offline.** A queue could store a change twice or over a newer one, and AI apps change the same entries.
- **Pages come from the server first,** although the cache would be faster. The usual way, cache first, shows the version before the last one after every update.
- **`manifest.json` instead of `manifest.webmanifest`,** because the backend already serves JSON with the right type.
- **Going back is corrected in the same task,** because it changes the same code. The today screen kept its old values, which the overseer confirmed in Chromium with its real page cache.
- **Tests on the four platforms are the task after that,** with simulators where possible.
- **026 was merged although four existing tests changed for a reason its criterion did not name.** The page now loads by itself when the connection comes back, so their button "Try again" was gone too early. They expect the same as before.
- **After a logout without a connection, going back can show the old values once more,** marked as old, if the browser kept the page in memory. Accepted: without an answer of the server, the page cannot know about the logout.
- **Safari on the Mac is tested by the user,** not in task 027. It needs a trusted certificate or a changed setting on the user's computer, and the real installation has HTTPS anyway.

## 2026-12-30: History

- **025 was merged with one known gap,** the one above about going back. It is older than 025 and no criterion covered it.
- **025 was corrected before the merge.** Its new test depended on the fonts of the computer and failed only on GitHub. A test that needs a certain layout has to create it itself.
- **CI runs three parts per browser with 45 minutes each.** With two parts and 30 minutes, a slow package server was enough to stop one. All runs until then used about 1,150 minutes, and a private repository has a monthly limit.
- **Weeks and days, without averages or charts.** Trends come after v1 together with `log_weight`. An average would also have to come from the server, because the dashboard calculates nothing.
- **Weeks start on Monday,** as in ISO 8601 and in the default timezone's region. A setting for it is not worth its cost.
- **Dates are in the address,** so that going back and reloading work without code of our own.
- **Installation and offline use are a task of their own** after the history, because a service worker affects every page.

## 2026-12-30: Quick logging on the phone

- **The iPhone asks for text, not for a number.** The worker of 024 found that iOS reads `1,5` as 15 with the language English and the region Germany.
- **The iPhone sends its JSON as text,** for the same reason, and because pasting is easier than building it from fields.
- **CI also runs for changes of `quick-logging.md`,** because tests read it. Part of 025.
- **Guides and scripts to paste instead of files to import.** A shortcut for the iPhone has to be signed with an Apple account, and a link to iCloud would depend on one. A file for Android could contain a token when a user passes it on.
- **Before the history of the dashboard,** because logging matters more than looking back, and it completes milestone 5.
- **Errors of `/oauth/authorize` stay JSON for now.** An app that works never shows them. Decide again after the test with a real app.

## 2026-12-30: Page for agreeing and new name

- **Both buttons of `/connect` wait for one second.** A proposal of the worker, accepted: a double click on "Log in" could otherwise allow a stranger's app.
- **021 and 022 were merged together.** All criteria of both are met.
- **`/connect` has no navigation,** although every other page has one. The owner comes from another app and should decide, not look around.
- **"Allow" never has the focus by itself.** The page can appear right after the login, where a second Enter would otherwise allow a stranger's app.
- **A decision without an answer is not repeated.** The app starts again. The lost code gives no access, because only the app could use it.
- **`CLAUDE` gets no alias.** The only installation gets the scripts together with the server, and a second name would have to be explained forever. Existing tokens are renamed by the migration and keep working. An update that fails restores the database too, so the older version never meets the new name.
- **The page and the name are one task,** because both change the dashboard and its tests, so two workers would touch the same files.

## 2026-12-30: Any AI model

Requested by the user: the project must work with any AI model.

- **The model never mattered, the app does.** The server calls no model and speaks MCP, an open standard. So the goal is that every app with MCP can connect, whatever model it runs. A model without such an app cannot use Sammich directly.
- **Sammich gets its own OAuth login.** Until now, only a fixed token worked, which Claude and Mistral accept. ChatGPT requires OAuth 2.1, and Google recommends it for Gemini. Sources, read on 2026-12-30: [OpenAI](https://developers.openai.com/plugins/build/auth), [Google](https://developers.google.com/connected-apps/mcp/oauth), [Mistral](https://docs.mistral.ai/vibe/work/web/connectors/mcp-connectors), [Claude](https://claude.com/docs/connectors/building/authentication), [MCP](https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization).
- **Dynamic registration instead of metadata documents.** Google and Mistral need it, and all others support it. With metadata documents, the server would load addresses that strangers name.
- **No refresh tokens, but access tokens for one year.** OAuth 2.1 demands that refresh tokens of public apps are replaced at every use, and Google demands that they are not. A token that the owner can see and revoke is simpler, and tokens entered by hand live even longer.
- **Our own small implementation instead of Spring Authorization Server.** Needed is one flow, for one user, one resource and one scope, that ends in our existing tokens and uses our existing login. The large library would bring its own storage, clients and filters into 512 MB. The rules are written down in `ARCHITECTURE.md`, and the official MCP clients test it from outside.
- **`Accept` is read generously.** The answer is always JSON, so refusing `*/*` protected nothing.
- **The names follow later.** The kind `CLAUDE` becomes `ASSISTANT` together with the page `/connect`, after the new design is merged, because both change the dashboard.

## 2026-12-30: New design

Requested by the user: the dashboard gets the design of the project "AeroCal Calorie Tracker" in Google Stitch.

- **A copy is in `docs/design/aerocal/`**, because workers cannot reach the project in Stitch. The portrait of the invented user was removed. If the design changes in Stitch, the copy has to be renewed. Last renewed on 2027-01-01 with the second design.
- **Only the look is adopted, not the invented features.** The design shows water, activity, streaks, meal types, planned meals and accounts with e-mail. None of them exists in the data model, and accounts are out of scope for v1. Showing them without a function would be misleading. Water and meal types are candidates for after v1.
- **No Tailwind and no icon font.** The HTML of Stitch is a reference and no source code: it loads scripts and fonts from other servers, which the Content Security Policy blocks for good reason. CSS Modules stay.
- **Fonts are part of the repository.** Alata, Instrument Sans and Spline Sans Mono have the SIL Open Font License, which allows that.
- **Some colours of the design are too weak** for borders and text (1.7:1 for borders of inputs, 3.7:1 and 4.1:1 for text). The dashboard uses stronger ones of the same palette there.
- **The logo was drawn anew**, which the user left open. The three bars of the design sit in a circle at the top left, where apps have their menu button. The new one keeps the idea of layers: two slices of toast with a green filling, like the picture on the login.
- **"Daily stack"** is the heading of the card for calories, as the user has chosen it.
- **018 and 019 are merged first.** 019 changes the same files, and the widget gets the new colours afterwards.

## 2026-12-30: Test with Claude, widget and tokens

**The test with Claude (013) passed** on the real installation, also over mobile data. No problem was reported. Its log confirmed what was assumed:

- Claude first asks with protocol 2026-07-28, gets "method not found", and falls back to `initialize` with 2025-11-25. `STATELESS` stays.
- It sends `Accept: application/json, text/event-stream`, which `/mcp` accepts, and no `Origin`. The check of `Origin` stays for browsers.
- Tool calls took up to 43 ms on the server.

Settled for tasks 018 and 019:

- **Scriptable stays.** Its documentation moved from `docs.scriptable.app` to `scriptable.app/docs`, and version 1.8.5 is from November 2026.
- **The widget stops after the first 401 or 403.** Otherwise a revoked token would block the login at home, because all devices there share one address.
- **The widget always shows the time of its data.** iOS can leave it unchanged for hours, so "new" cannot be promised.
- **The dashboard gets a page for tokens before the history.** The widget and Shortcuts need a token on the phone, and copying it from the page there is easier and safer than sending it from the server.
- **In an unprivileged LXC container, Compose must not use `devices:`.** Docker cannot create device nodes there. Bind mounts with `volumes:` work.

## 2026-12-30: Review of task 016

- **016 was merged with a known gap.** After a lost answer, the form for targets can say "Nothing was changed" although the server has other values. No criterion covered it, Sammich is not installed anywhere yet, and task 017 fixes it before the installation matters.
- **Forms do not compare with old data.** Sending a value twice is harmless, because every change of the dashboard can be repeated. A wrong "Nothing was changed" is not.
- **An empty session cookie is not removed, and a failed login removes no cookie.** An empty one is no credential, and the login does not check the cookie, which can be a valid session.
- **The end-to-end tests are split in CI.** WebKit needs more than 10 minutes in one part, and the suite will grow.

## 2026-12-30: Dashboard, second part

Settled for task 016.

- **An invalid session cookie is removed with the 401 or 429.** This changes the contract. Before, the browser sent an ended session with every visit, and ten visits in 15 minutes blocked the login. It still counts once. A server error never removes the cookie, otherwise a short failure of the database would log the owner out.
- **Accepted:** if a request with an ended session is still running while the owner logs in again in another tab, its answer can remove the new cookie. The owner then has to log in once more.
- **Forms send only what changed.** The API returns rounded values, so a form that sends everything back would change stored values without being asked.
- **Amounts are edited only in g or ml.** Entries do not store the serving size, so a number of servings could not be shown reliably.
- **Numbers with three decimals are refused in forms**, because `1.234` is one thousand in German. Nothing is stored with more than two decimals anyway.
- **Screenshots are not committed any more.** They are made when needed in a folder that Git ignores. Otherwise every change of the design would add 1 MB to the repository and alter an old report.

## 2026-12-30: Dashboard

- **It starts before milestones 4 and 5**, because it depends on neither and the hosting decision takes the user's time. The worker uses its own worktree, since the user tests from the main checkout.
- **Only Next.js and React at runtime**, with CSS Modules. Few screens do not justify a UI library, and every dependency has to be kept up to date.
- **English texts, numbers in the browser's format.** Translations can follow after v1.
- **End-to-end tests run against the real stack in Chromium and WebKit.** WebKit in Playwright is close to Safari on the iPhone, but not the same.

Settled during task 014:

- **Times use the server's timezone**, and the screen says so if the device has another one.
- **After midnight, yesterday's data disappears at once**, also within the 30 seconds between two refreshes.
- **A "Refresh" button exists**, because an open tab does not update by itself.
- **Without HTTPS, Safari cannot log in.** It does not store the `Secure` cookie. The login says so, and the tests use a small HTTPS proxy.
- **ESLint 9 and TypeScript 6**, because plugins of the Next.js configuration do not support ESLint 10 and TypeScript 7 yet.

## 2026-12-30: Memory

- **The app must run in 512 MB, also under load.** The review of task 011 showed that Linux kills it at 768 MB with 20 parallel clients, while a smaller heap alone does not help. The cause was the memory allocator of glibc, which kept freed memory. Fixed in task 012 with two arenas, the serial collector and limits for all large areas.
- **Requests run on virtual threads.** With platform threads, 200 slow clients blocked every other request.
- **Requests wait or are refused when there are too many.** One user needs little parallelism, and a flood from strangers must not stop the app.
- **The test with Claude gets its own stack, volume and passwords**, so it cannot touch real data and can be removed completely.
- **The test uses a Cloudflare Quick Tunnel** (superseded, see "Hosting")**.** It needs no account and no installation, and its address ends with the test. Its lack of support for server-sent events does not matter, because the MCP server answers with plain JSON. It is not meant for permanent use.

## 2026-12-30: Targets

Requested by the user as an extension of v1. Milestone 2 was already merged, so it is the next task, before the test with Claude.

- **A fixed formula is not an "AI diet plan".** The server calculates with published values and shows every assumption. Meal plans and recommendations of foods stay out of scope.
- **Start dates in the past are rejected.** They would change how past days are evaluated, which the request rules out.
- **Below 800 kcal is always rejected, below 1200 kcal is a warning** when the user sets targets directly. NICE allows less than 800 kcal only within a specialist service. The user may have good reasons for something in between.
- **Suggestions have stricter limits than direct settings,** because they are the server's own recommendation.
- **Activity factors come from the DGE,** not from the widespread 1.2 to 1.9. That scale has no comparable official source, and 1.2 describes people who can hardly move.
- **Age counts from the year alone.** The error of at most one year changes the result by about 10 kcal.
- **Protein counts the weight only up to a BMI of 30,** otherwise the result would be unrealistically high for heavy people. This is our own rule.
- **Maintaining a weight below a BMI of 18.5 gives a warning**, added after the review of task 011. Gaining weight does not, because it is the right direction.
- **Body data is not stored.** The weight log in milestone 7 will store weight, and only when the user logs it.
- **`targetsSet` was added to the summary,** so the widget and the dashboard do not have to derive the state.
- **Suggestions are available only through MCP** in v1. The dashboard form in milestone 6 shows and changes targets.

## 2026-12-30: MCP tools

- **Results are JSON in one text content**, without structured content and output schemas. Sending both would double the size of every result for no benefit in Claude.
- **`save_product` and `set_targets` are marked as destructive**, because they can replace values. Anthropic's guidelines ask for this hint on every tool that changes data. Claude may then ask for confirmation; the user can allow the tools permanently.
- **`search_products` works without a query** and returns recent products. "The same as yesterday" is a common request.
- **Input is checked by our own code, not only by the schema**, so MCP and REST have the same rules and errors.

## 2026-12-30: Protection against abuse

- **10 failures in 15 minutes per address**, in memory. Tokens are random and cannot be guessed; the limit protects the owner password and keeps the load low. A restart resets it, which is acceptable for one instance.
- **Attempts during a block do not extend it**, so an attacker who shares an address with the user cannot lock them out forever.
- **Guessing from many addresses is not limited.** A global limit would let anyone lock the user out. The protection is a long password, so the guide recommends a generated one.
- **Without `SAMMICH_TRUSTED_PROXIES`, all clients behind a proxy share one counter.** Tokens still work then, but strangers can block the dashboard login. The deployment guide must cover this setting.
- **`/mcp` accepts the origins `claude.ai` and `claude.com`.** The MCP specification demands the check. Whether Claude's servers send the header is not documented; it is checked in the test through the tunnel.

## 2026-12-30: Authentication

- **Authentication takes two tasks:** first credentials and permissions, then rate limiting, proxies and size limits. Both are finished before the first tunnel.
- **Plain Spring Security with one filter of our own**, instead of the community module for MCP security. That module's documentation calls it work in progress, and MCP and REST need the same tokens.
- **Claude, Shortcut and widget tokens do not expire.** A widget that stops working after a year without warning helps nobody. They can be listed and revoked, and the list shows the last use.
- **The session cookie is always `Secure`**, without an exception for development. Logging in without HTTPS therefore depends on how a browser treats localhost.
- **Changing the owner password does not end sessions.** They are revoked through the token list. The setup guide must say so.
- **`scripts/create-token.sh` creates tokens until the dashboard can.**

## 2026-12-30: Editing entries

- **`SERVING` is rejected if the product changed between g and ml since the entry was logged.** A serving in ml would otherwise be calculated with values per 100 g.
- **Numbers allow 20 decimals instead of 10**, because clients send a third as 0.3333333333333333.

## 2026-12-30: Logging meals

- **Items of one call get `created_at` values one microsecond apart**, in the order of the request. This keeps their order without another column.
- **Only the resulting amount is rounded, not the number of servings.** Corrected after task 006: a third of a 150 g serving would otherwise be 49.5 g.
- **Editing in servings uses the product's current serving size**, because the entry stores none. The nutrition values still come from the entry's snapshot.
- **Editing an estimate replaces all its values.** A partial change would need rules for which values still belong together.
- **`eatenAt` before 2000 is rejected**, because such a day could be stored but not read.
- **Estimates are limited to 10,000 kcal and 1,000 g per macro.** Larger values are typing errors.
- **An unknown product in a meal is a validation error with the item's path**, not `NOT_FOUND`, so the client knows which item is wrong.
- **Deleted meals do not count as possible duplicates.** Deleting and logging again is a correction.
- **Two simultaneous calls without a key are not flagged as duplicates.** The flag is a hint. Reliable protection needs the key.
- **`.gitignore` excludes only `/backend/target/`**, so a source folder named `target` can no longer go missing.

## 2026-12-30: Database

- **Product search combines "contains" with word similarity from 0.45.** Measured: with the defaults, "Skir Natur" does not find "Skyr Natur (Example Dairy)" (0.57), "Joghurt" scores exactly 0.50 for "Jogurt Natur", and "Ei" finds "Hühnerei" only through "contains" (0.33). A search shows candidates, so an extra result costs less than a missed one.
- **JSON is read strictly.** Numbers sent as text are rejected. The Shortcuts guide in milestone 5 must say that amounts are sent as numbers.
- **Unknown JSON fields are rejected.** A typo such as `fiber` would otherwise silently lose a value.
- **Database error details stay out of all logs.** They contain product names and meal values. Implemented with the first service task.
- **`numeric` columns reject `NaN`**, because a single one would spoil every sum.

## 2026-12-29: Product and process

- **Name: Sammich.** Chosen by the user. There are many small GitHub repositories with this name and no matching app in the German App Store. No trademark search was done.
- **Licence: AGPL-3.0, added at the start** instead of milestone 8, because public code without a licence is not open source. AGPL keeps modified hosted versions open.
- **Milestones 5 (Shortcuts, widget) and 6 (dashboard) run in parallel** after milestone 4. The widget opens the dashboard, so neither is finished until the today screen exists.
- **Platforms:** one responsive PWA for iOS, Android, macOS and Linux, with iOS and Android first. The v1 widget is iOS only. An Android widget is a post-v1 candidate.

## 2026-12-29: Stack

- **Java 25 LTS, Spring Boot 4.2, Spring AI 2.1.** Current stable versions. Spring AI 2.1 requires Boot 4.2.
- **PostgreSQL 18, not 19.** 19 has only had its first release.
- **Flyway in the version managed by Spring Boot** (12.x), although 13 exists, to stay on a tested combination.
- **Maven with wrapper**, single module in `backend/`.
- **Spring Data JPA with `ddl-auto=validate`.** Most familiar to contributors. Revisit if the memory measurement in milestone 3 makes hosting expensive.
- **Next.js as a static export served by Spring Boot.** Login is handled by Spring on the same origin, so static export conflicts with neither authentication nor PWA. One less container to run.
- **Build stages run on the native build platform.** The jar is platform-independent, so only the runtime image differs. This avoids slow emulated Java builds.

## 2026-12-29: MCP and authentication

- **MCP protocol `STATELESS`** (`spring.ai.mcp.server.protocol=STATELESS`).
  - The default is SSE, which is deprecated.
  - `MODERN` serves only specification 2026-07-28. Anthropic's docs say some Claude connections still start with the older `initialize` handshake, and Spring AI cannot serve both generations from one server.
  - Compared with `STREAMABLE`, there are no in-memory sessions to lose on restart, and tools need none.
  - To be confirmed with a real Claude connection in milestone 3.
- **Claude authenticates with a static bearer token** in a request header, supported for custom connectors on all plans. An OAuth server for one user would be a lot of security-critical code for little gain. If the user's connector dialog does not offer it, fall back to OAuth.
- **One opaque token mechanism for all clients.** Token kinds have fixed permissions. No configurable scopes. Only SHA-256 hashes are stored, which is sufficient for 256-bit random tokens.
- **Rate limiting counts failures only and never blocks a valid token.** All Claude users share Anthropic's outbound addresses, so blocking an address would let a stranger lock the user out. Dashboard login is the exception: it uses a password, so all attempts from a blocked address are rejected.
- **Localhost only until authentication exists** (done with tasks 008 and 009)**.** Authentication is the first task of milestone 3.

## 2026-12-29: Domain

- **Estimates carry totals supplied by the client.** An entry without a product has no other source for its values. This is the only case where Claude supplies calculated values, and it is always flagged.
- **Servings and per-serving labels are converted by the backend**, so Claude never does math.
- **`log_meal` accepts product IDs, never names.** Ambiguity is resolved in `search_products`.
- **Entries store per-100 values as well as totals.** Editing an amount recalculates from the entry's own snapshot.
- **Targets have an effective date**, so new targets do not change past days.
- **`local_date` is stored when logging.** A later timezone change does not move old meals.
- **UUIDs instead of numeric IDs.** A mistyped UUID fails, while a mistyped number silently hits another product.
- **Idempotency keys are globally unique and stay after entries are deleted**, so a retry cannot recreate a deleted meal.
- **Possible duplicates are flagged, not blocked.** An LLM may send a new key on a retry, but eating the same thing twice is legitimate.
- **Label plausibility follows EU rules** (Regulation 1169/2011, Annexes I and XIV). Carbohydrate includes polyols there, so polyols are subtracted before applying 4 kcal/g. This corrects the formula first proposed. The result is a range, because erythritol counts as a polyol but has 0 kcal/g.
- **Hard delete for entries.** The response contains the deleted entry, so it can be logged again.
