# Task 017: Changes without a clear answer, log limits and checks in CI

You are a worker on Sammich, a self-hosted nutrition tracker. This task closes gaps that reviews have found. It adds no feature.

## 1. Goal and context

On a phone, the connection sometimes breaks after a change has reached the server but before its answer arrives. The dashboard then must not claim anything it does not know. The review of task 016 reproduced three cases where it does:

| Case | What happens today |
|---|---|
| **A.** Targets: protein 150 is changed to 160, and the answer gets lost. The user enters 150 again and saves. | The form says "Nothing was changed." and sends nothing. The server has 160. |
| **B.** Upcoming targets: the answer of a deletion gets lost, and the user closes the dialog with "Keep targets". | The page still lists the deleted targets, without a hint. |
| **C.** Entry: 250 g is changed to 300 g and stored, but the refresh after it fails. The user opens the entry again, which shows 250, types 250 and saves. | The dialog closes without sending anything. The server has 300. |

Besides that, the logs of `app` and `db` can fill the disk of a small server, CI does not check the scripts for the installation, and the end-to-end tests have become slow there.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Dashboard", with the new part "Changes without a clear answer", and "Deployment"
3. `docs/reports/016-dashboard-edit-and-targets.md`: "Patterns" and "Deviations"
4. `dashboard/src/lib/useLoad.ts`, `entryForm.ts`, `targetsForm.ts`, `dashboard/src/components/`, `dashboard/e2e/entries.spec.ts`, `targets.spec.ts`
5. `compose.yaml`, `deploy/`, `.github/workflows/ci.yml`

## 2. Scope

You may create or change only:

- `dashboard/src/**`, `dashboard/e2e/**`
- `compose.yaml`, `deploy/compose.yaml`, `deploy/tests/**`
- `deploy/*.sh` and `scripts/*.sh`, only if `shellcheck` finds something
- `.github/workflows/ci.yml`
- `docs/reports/017-unclear-answers-and-checks.md`

Build the following.

**Changes without a clear answer** (dashboard)
- As described in `docs/ARCHITECTURE.md` under that name, for entries and targets. Cases A, B and C must be gone.
- Prefer one place for both screens, for example `useLoad`, which already knows whether its data is old. `EntryDialog` has a solution of its own for a part of this. Keep it, extend it or replace it, but do not leave two rules for the same thing.

**Log limits**
- `app` and `db` get the driver `local` with `max-size: 5m` in both Compose files, like `backup` and `tailscale`.

**CI**
- A new job checks all scripts in `deploy/`, `deploy/tests/` and `scripts/` with `shellcheck`, and runs `deploy/tests/compare-compose.sh`. `publish` needs it.
- The job `e2e` runs each browser in two parts, with `--shard`. Together they must be the whole suite.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. The backend and its endpoints do not change.
- "Only changed fields are sent" still applies whenever the data on the screen is up to date.
- `CLAUDE.md`, all rules. Pin every new action in CI to a commit, like the existing ones. Jobs keep `contents: read`.

## 4. Non-goals

- No queue of changes for later, no offline mode, no automatic repetition of a change
- No other change of screens or texts than needed for the three cases
- No new dependency, no change of the backend, no change of `sammich.sh` beyond findings of `shellcheck`
- No upload of logs or screenshots from CI

## 5. Acceptance criteria

1. An end-to-end test for each of the cases A, B and C, against the real stack. In A and C, the server has the value that the user entered last. In B, the list equals the API after the dialog is closed, without another action of the user. Each test fails with the code of `main`; the report shows that.
2. The same as A for four empty fields: targets are saved for the first time, the answer gets lost, the user empties the fields and saves. The confirmation appears, and afterwards the server has no targets.
3. If loading again also fails, the screen says that the data is old. After "Try again", it equals the API.
4. With data that is up to date, saving unchanged values still sends nothing, for entries and targets. The existing tests for this stay as they are.
5. The input stays after an error, also when the data is loaded again in the background. A double click or a repeated Enter still sends one request. An ended session still causes a single 401.
6. No existing test is weakened or removed. The report lists every changed one with its reason.
7. Lint, type check, unit tests, build and all end-to-end tests pass in Chromium and WebKit at all three sizes. The new tests pass 20 times in a row in both browsers at 375 × 667.
8. In a running stack from each Compose file, `docker inspect` shows the driver `local` with `max-size` 5m for `app` and `db`. `docker compose logs app` and `./sammich.sh logs app` still work.
9. `deploy/tests/compare-compose.sh` and `shellcheck` pass. The report shows that the new job would fail: once with a finding of `shellcheck`, once with a difference between the Compose files. Do not commit these two.
10. The number of tests in both parts of a browser together equals the number without `--shard`. The report names all three.
11. The workflow file is valid, checked with `rhysd/actionlint` in Docker.

CI itself runs only after the overseer has pushed the branch.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout:

```bash
git worktree add .claude/worktrees/017-unclear-answers-and-checks -b task/017-unclear-answers-and-checks main
```

**Node 24** is needed, but `node` on this computer may be older. Check `node -v`. If it is, install it outside of the repository and put it first in the path, without changing the system:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

The end-to-end tests start their own stack and remove it. Runs with different numbers in `E2E_STACK` can work at the same time, up to four with `--fully-parallel --shard=1/2` and `2/2` per browser. The complete suite then takes about 5 minutes.

To lose an answer in a test: `route.fetch()` and then `route.abort()`, as in "a change that was stored without an answer is found out" in `entries.spec.ts`.

`shellcheck` runs without an installation:

```bash
docker run --rm -v "$PWD:/w:ro" -w /w koalaman/shellcheck:stable deploy/*.sh deploy/tests/*.sh scripts/*.sh
```

Use throwaway stacks with their own project name, port and `.env`, and never touch another stack. Before finishing, run in `dashboard/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`, `npm run e2e`. The backend does not change, so its tests are not needed.

Commit all your work on your branch, including the report. Do not merge or push. Never print passwords or tokens. Remove every container, volume and image you created. Keep the worktree.

## 7. Report

Write `docs/reports/017-unclear-answers-and-checks.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** important files with one line each
2. **The rule:** in at most five lines, how a form decides what it sends
3. **Changed existing tests:** each with its reason
4. **Test output:** the final lines of all checks
5. **Acceptance criteria:** each number with pass or fail and how you checked it
6. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `017 done` or `017 blocked: <reason>`.
