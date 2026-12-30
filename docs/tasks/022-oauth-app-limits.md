# Task 022: Correct the limits for apps that register

You are a worker on Sammich, a self-hosted nutrition tracker. Task 021 lets every AI app connect with OAuth. Its review found two limits that were wrong in the contract, not in the work. This task corrects both on the same branch, so that 021 can be merged.

## 1. Goal and context

- **Gemini could not register.** Google names six redirect addresses for it, and an app was allowed five.
- **One stranger could block all new connections for a day** by registering 100 apps from 10 addresses, because new ones were refused while 100 were waiting.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Connecting AI apps", above all "Redirects" and "Limits". It is already corrected and is the contract.
3. `docs/DECISIONS.md`: "Second handover", "Any AI model" and "Third handover"
4. `docs/reports/021-any-ai-app.md`: "Threats", "Deviations" and "Open problems"
5. In `backend/src/main/java/sammich/auth/`: `OAuthApps`, `OAuthConnections`, `OAuthController`. In the tests: `OAuthTests`, `OAuthLimitTests`, `OAuthFlowTests`.

## 2. Scope

You may create or change only:

- `backend/src/main/java/sammich/auth/OAuthApps.java`, `OAuthConnections.java`, `OAuthController.java`
- `backend/src/main/resources/db/migration/V2__add_oauth.sql`: only the constraint `oauth_app_redirect_uris_count`. The migration was never merged, so it may still be edited.
- `backend/src/test/java/sammich/auth/OAuth*.java`, `backend/src/test/java/sammich/DatabaseSchemaTests.java`
- `docs/guides/connect-ai-apps.md`
- `docs/reports/022-oauth-app-limits.md`

Build the following.

**Up to 10 addresses per app,** in the code and in the constraint.

**The oldest waiting app makes room.** An app is waiting as long as it never got a token (`connected_at` is null).

- When 100 are waiting, a new registration removes the oldest one that has neither a request that is still open nor a code that is still valid. Then it is stored, and the answer is 201.
- Only if all 100 have one of them, the answer is 503 with `Retry-After: 600`, because requests end after 10 minutes. The text no longer says "tomorrow".
- Apps that are connected are never removed, also not if their token was revoked.
- Counting, removing and storing stay in one transaction, under the lock on `oauth_app`, and tables are used in the same order as before. Task 021 had a deadlock here.
- A registration that will be refused must still not wait for that lock.

**An app can now disappear while it asks.** `GET /oauth/authorize` finds the app first and stores the request later. If the app is removed in between, the foreign key fails, which would be an error 500. Then the answer must be the same as for an unknown app: 400, without a redirect. And an app whose request was just stored must not be removed together with it. Under `READ COMMITTED`, a `DELETE` that waited for a lock does not look again at other tables, so check this case on purpose.

**Guide** `connect-ai-apps.md`:

- Gemini is no longer refused because of its addresses. Do not say that it works: it was not tested, and the user in the linked report saw all six addresses accepted, but Gemini never exchanged the code. Say that in one or two sentences.
- "Too many apps are waiting": try again in 10 minutes.
- "is not a registered app": an app is also forgotten earlier if many others register.

## 3. Contracts

- `docs/ARCHITECTURE.md`, "Connecting AI apps"
- `CLAUDE.md`, all rules. Nothing about apps, addresses or codes gets into the logs, also not with the new error.

## 4. Non-goals

- No page `/connect`, no renaming of the kind `CLAUDE`, no change in `dashboard/`, `clients/` or `deploy/`
- No wildcards in redirect addresses. Google's page writes its six with `*` at the end, but addresses are compared exactly.
- No other limit, no new setting, no separate job, no new dependency
- `docs/reports/021-any-ai-app.md` stays as it is. The overseer updates `ARCHITECTURE.md` and the other documents.

## 5. Acceptance criteria

Each with a test, unless it says otherwise.

1. An app registers these six addresses at once and connects with each of them, up to a call of `/mcp`: the hosts `oauth-redirect`, `oauth-redirect-sandbox` and `oauth-redirect-test`, each below `googleusercontent.com`, each with a path below `/r/` and one below `/a/`, such as `/r/user_bound_custom-mcp-1-sammich_example_com`.
2. 10 addresses are accepted. 11 get 400 with `invalid_redirect_uri`, and the database refuses 11 too.
3. With 100 waiting apps from strangers that never asked for anything, a new app registers and connects. The table still has 100 waiting apps, and exactly the oldest is gone.
4. An app with an open request, and one with a valid code, are not removed although they are the oldest. The next oldest is. After the request has expired, or the owner has refused, the app can be removed.
5. If all 100 have an open request, the answer is 503 with `Retry-After: 600`, and nothing is removed. After 10 minutes, a new app can register.
6. Connected apps are never removed, also with a revoked token. 10,000 registrations from different addresses leave 100 waiting apps and every connected one.
7. **At the same time:** registrations that need space, together with requests of the oldest waiting apps. No answer is 500 and nothing gets stuck. Whenever `/oauth/authorize` redirects to `/connect`, that request exists and can be allowed. Run this test 20 times in a row and put the result into the report.
8. An app that is removed between being found and storing its request gets the 400 of an unknown app. If this cannot be tested without changing the code only for the test, explain in the report how the code guarantees it.
9. `./mvnw verify` passes. Existing tests change only where they expect the old limits: five addresses, 503 with 100 waiting apps, one day. The report lists each with its reason.
10. The guide says what section 2 demands (no test).

## 6. Branch and commands

The branch and its worktree exist already. **Do not create new ones.** Work only in `.claude/worktrees/021-any-ai-app`, on the branch `task/021-any-ai-app`. `main` was merged into it, so the documents there are current.

Docker must run, for Testcontainers. Run `./mvnw verify` in `backend/` before finishing. You need no other stack. Never touch one that you did not start.

Commit all your work on that branch, including the report. Do not merge, push or rewrite history. Keep the worktree.

## 7. Report

Write `docs/reports/022-oauth-app-limits.md` and commit it on the branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **Locks:** the order in which registering, asking, deciding and exchanging lock tables and rows, and why they cannot wait for each other
3. **Changed existing tests:** each with its reason
4. **Test output:** the final lines of `./mvnw verify`, and of the 20 runs of criterion 7
5. **Acceptance criteria:** each number with pass or fail and the name of its test
6. **Deviations** and **Open problems**, including what a stranger can still do with these limits

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `022 done` or `022 blocked: <reason>`.
