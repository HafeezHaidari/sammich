# Report 022: Correct the limits for apps that register

All 10 acceptance criteria pass locally. An app can register up to 10 addresses, and the oldest waiting app that is not in use makes room for a new one. No real app was tested, also not Gemini. CI has not run, because nothing was pushed.

A stranger can still block new connections, but only with constant effort instead of once a day, see "Open problems".

## Changes

| File | Content |
|---|---|
| `backend/…/auth/OAuthApps.java` | the oldest unused app makes room, 503 with 10 minutes, cleaning up skips rows that are in use, `keep` locks an app |
| `backend/…/auth/OAuthConnections.java` | storing a request returns nothing if the app is gone, and deciding and exchanging lock the app first |
| `backend/…/auth/OAuthController.java` | 10 addresses, and the 400 of an unknown app also if it disappears while it asks |
| `backend/…/db/migration/V2__add_oauth.sql` | the constraint `oauth_app_redirect_uris_count` allows 10 |
| `OAuthLimitTests`, `OAuthFlowTests`, `OAuthAttackTests`, `DatabaseSchemaTests` | new and changed tests, see below |
| `docs/guides/connect-ai-apps.md` | Gemini, "Too many apps are waiting", "is not a registered app" |

## Locks

"App", "request" and "code" are rows of `oauth_app`, `oauth_request` and `oauth_code`.

| Step | Locks, in this order |
|---|---|
| **Registering** | 1. nothing, if all 100 are in use: 503. 2. table `oauth_app` (`SHARE ROW EXCLUSIVE`). 3. apps older than a day (`FOR UPDATE SKIP LOCKED`), then their removal. 4. the oldest unused app (the same), then its removal. 5. expired requests, then expired codes (both `SKIP LOCKED`). 6. the new app |
| **Asking** | cleaning up: steps 3 and 5, each without the table lock. Then, in a transaction of its own: the app (`FOR KEY SHARE`) and the new request. Then, in another one: surplus requests of the app (`SKIP LOCKED`) |
| **Deciding** | the app (`FOR KEY SHARE`), the request, the new code |
| **Exchanging** | the app (`FOR KEY SHARE`), the code (`FOR UPDATE`), the new token, the app (`UPDATE`, which also needs the table) |

**Why they cannot wait for each other**

- **The app always comes first.** Whoever waits for an app holds no request and no code yet.
- **Registering and cleaning up never wait for the row of an app.** An app that is asking, deciding or exchanging is locked, so it is skipped.
- **An exchange can wait for the table while it holds its app and code.** The registration that has the table skips both, finishes, and the exchange continues.
- **Removing an app also removes its requests and codes,** and can wait for them. Whoever holds them without holding the app never waits for an app or its table: the two steps that delete expired and surplus rows, and an exchange with the code of another app, which only revokes a token or fails.
- **Cleaning up can wait for the table while it holds expired apps.** The registration skips those too.

**Why no request disappears with its app**

- A request that is being stored locks its app, so the app is skipped.
- A request may be stored after the registration has searched, but before it has locked the app. So the app is locked first, and a second statement checks again and removes it. Under `READ COMMITTED`, only a new statement sees the new request. If there is one, the search starts again.
- From then on, nobody can store a request for this app: `FOR KEY SHARE` waits for `FOR UPDATE`.

**The error 500 cannot occur,** because the request is stored with `INSERT … SELECT … FROM oauth_app … FOR KEY SHARE`. If the app is gone, no row is inserted. Otherwise, the lock keeps the app until the request is stored. So there is no foreign key error that would have to be caught or could be logged.

## Changed existing tests

| Test | Change | Reason |
|---|---|---|
| `OAuthAttackTests.unsafeAddressesCannotBeRegistered` | the case with 6 valid addresses has 11 | old limit of five addresses |
| `OAuthLimitTests.floodOfRegistrationsNeitherFillsTableNorBlocksConnectedApp`, now `…NorBlocksApps` | every answer is 201. Before, 201 and 503 with `Retry-After: 86400` were expected. A connected app with a revoked token was added, so the table has one more app. | old 503 with 100 waiting apps, one day |

No other existing test changed.

## Test output

```text
./mvnw -o verify
[INFO] Tests run: 1372, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  02:38 min
```

**Criterion 7, 20 times in a row.** For this, a copy of the backend outside of the repository had `@RepeatedTest(20)` instead of `@Test`. Each run has 40 rounds with 12 registrations and 12 asking apps at once. The other test runs were using the same computer meanwhile.

```text
./mvnw -o test -Dtest='OAuthLimitTests#appsAskWhileOthersNeedTheirPlace'
[INFO] Tests run: 20, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 111.3 s -- in sammich.auth.OAuthLimitTests
[INFO] BUILD SUCCESS
```

**Do the tests find the errors?** Two other copies were broken on purpose:

| Copy | Result |
|---|---|
| the removal does not check again | `appsAskWhileOthersNeedTheirPlace` fails in 14 of 20 runs: 404 instead of 200 for the decision |
| the app is not locked first, and the request is stored with the old `INSERT … VALUES` | `appRemovedWhileItAsksIsUnknown` and `appRemovedWhileItConnectsIsUnknown` fail with 500 |

## Acceptance criteria

| # | Result | Test |
|---|---|---|
| 1 | pass | `OAuthFlowTests.geminiConnectsWithEachOfItsSixAddresses` |
| 2 | pass | `OAuthFlowTests.appRegistersUpToTenAddresses`, `DatabaseSchemaTests.appHasUpToTenAddresses` |
| 3 | pass | `OAuthLimitTests.strangersCannotBlockNewApp` |
| 4 | pass | `OAuthLimitTests.appsInUseDoNotMakeRoom`, `appWhoseRequestIsJustBeingStoredIsKept` |
| 5 | pass | `OAuthLimitTests.newAppsWaitWhileAllOthersAreInUse`. The test holds the lock on `oauth_app` meanwhile, so it also shows that the 503 does not wait for it. |
| 6 | pass | `OAuthLimitTests.floodOfRegistrationsNeitherFillsTableNorBlocksApps` |
| 7 | pass | `OAuthLimitTests.appsAskWhileOthersNeedTheirPlace`, 20 of 20 |
| 8 | pass | `OAuthLimitTests.appRemovedWhileItAsksIsUnknown`. The test removes the app in a transaction of its own and finishes it only when the request waits for it. No code exists only for the test. |
| 9 | pass | output and table above |
| 10 | pass | no test: `connect-ai-apps.md`, sections "Which app", "Gemini" and "If it does not work" |

## Deviations

- **Deciding and exchanging changed too,** although the task names only registering and asking. They locked the request or the code before the app. If the app was removed at that moment, for example because its day ended, both could have waited for each other.
- **Cleaning up skips rows that are in use** instead of waiting for them. The next registration or request removes them.
- **An open request does not protect an app from the end of its day.** That is the contract, and `appWithoutTokenEndsAfterOneDay` expects it. So a request of the last 10 minutes of that day ends early.
- **An app that is locked at that moment is not replaced,** even if its request is then refused. The next oldest is.
- **`./mvnw` ran with `-o`,** because all dependencies were already there.

## Open problems

What a stranger can still do:

1. **Block new connections as long as they keep going.** 100 apps from 10 addresses, each with a request that is renewed every 10 minutes, keep all places in use. Requests are not limited per address. Everything is free again 10 minutes after the last one, and connected apps are not affected.
2. **Push out an app between its registration and its request.** This takes 100 registrations, so 10 addresses, within the seconds between the two. The app then gets the 400 of an unknown app and has to be added again.
3. **Make registrations wait for each other.** Those that find a place take turns, and each holds one of the 5 database connections meanwhile. Before, a flood was refused without that once 100 apps were waiting. The limit of 10 per address and hour remains. 10,000 registrations took less than 20 seconds in the test, but other requests were not measured during that time.

Others:

4. **Gemini was not tested,** see the guide.
5. **For the architecture document:** `oauth_app.redirect_uris` has 1 to 10 addresses. The section "Limits" is right as it is.
