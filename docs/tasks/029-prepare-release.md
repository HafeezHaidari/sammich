# Task 029: Prepare version 1.0.0

**Recommended:** Sonnet, effort medium, in a fresh session. Mostly documents and one small CI step.

## 1. Goal

Somebody who finds the repository understands in one minute what Sammich is, what it looks like and how to install it. The version becomes 1.0.0. Publishing itself is not part of this task: the owner decides whether the repository becomes public, and the overseer sets the tag.

## 2. Read

| What | Why |
|---|---|
| `README.md`, complete | gets a new structure. Its facts are checked, so keep them. |
| `docs/guides/self-hosting.md`, lines 1 to 90 and "What was tested" | installation, target of the facts about memory |
| `docs/guides/connect-ai-apps.md`, "Which app"; the first section of the other files in `docs/guides/`, except for `test-with-claude.md` | one true sentence per guide |
| `docs/STATUS.md`, "Open problems" | known limits. Choose the few that matter to users. |
| `.github/workflows/ci.yml`, jobs `image` and `publish` | the version check |
| `dashboard/e2e/screenshots.spec.ts` and `states.ts` | the pictures |

## 3. Scope

Create or change only:

1. **`README.md`,** at most 100 lines, in this order: what it is and for whom; two or three pictures; what it can do; what it does **not** do; how it fits together in three or four lines (AI app, server, dashboard, widget); install, with a link to the guide; the guides as a table; privacy and security in short; tested platforms; development, with a link; licence. The note "In development" goes away.
   - It must stay true: say which AI apps and devices were **not** tested, that one installation is for one user, and that the values are no medical advice.
   - Open Food Facts stays, with its licence.
2. **`docs/images/`:** at most three pictures of the dashboard, together below 500 KB, made with `npm run screenshots`: today on a phone in the light and in the dark mode, and today on a computer. With alternative texts in the README.
3. **`CONTRIBUTING.md`:** "Start from the source" and "Development" from the README, how to run the tests, that contracts are in `docs/ARCHITECTURE.md`, and that contributions are under AGPL-3.0. At most 80 lines.
4. **`docs/guides/self-hosting.md`:** the facts of "Memory" and what is missing from "Access" of the README. Do not repeat what is already there. All links to the moved parts of the README keep working.
5. **`CHANGELOG.md`:** one section "1.0.0" with "not released yet" as date. What it can do, in at most 15 lines, and the known limits. No list of tasks.
6. **`SECURITY.md`:** at most 20 lines. Problems are reported with GitHub's private report ("Security" > "Report a vulnerability"), never in a public issue, and never with real meals, tokens or passwords. Only the latest version gets corrections. No e-mail address.
7. **Version 1.0.0** in `backend/pom.xml`, `dashboard/package.json` and its lockfile (`npm version 1.0.0 --no-git-tag-version`).
8. **`.github/workflows/ci.yml`:** a tag `v*` is only published if it is `v` plus the version in `backend/pom.xml` and in `dashboard/package.json`. Otherwise, the job fails before it logs in to the registry. No other change.
9. The report.

**Not part of it:** features, corrections of code, the design, other texts in `docs/`, templates for issues, a website, badges, setting a tag, publishing anything.

## 4. Rules that matter here

- Texts are for people who can follow steps in a terminal, but do not know the code. Short sentences, English.
- Nothing about a real installation, its device, domain or address. Only invented data in pictures.
- `docs/INDEX.md` belongs to the overseer. Name new files in the report.
- No AI product is presented as required. Claude is the only one that was tested with a real account, with a token.

## 5. Acceptance criteria

1. The limits for lines and sizes in section 3 are met, and every fact that left the README is in one of the other files. The report has a list "old section: new place".
2. No statement claims more than the guides and `STATUS.md`. You looked at every picture, also enlarged.
3. All relative links and anchors in the changed files work, checked with a script.
4. Every command in the README and in `CONTRIBUTING.md` was run once as written, on a throwaway stack or a fresh copy. Exceptions are in the report.
5. The version check was run locally as the same script: right tag, wrong tag, and versions that differ.
6. Nothing depended on the old version: `./mvnw verify`, and `npm ci`, lint, type check, unit tests and build of the dashboard pass. The end-to-end tests run in CI.

## 6. Commands

```bash
git worktree add .claude/worktrees/029-prepare-release -b task/029-prepare-release main
```

Docker must run. The dashboard needs Node 24. Check `node -v`, and if it is older:

```bash
npm install --prefix "$TMPDIR/sammich-node" node@24
export PATH="$TMPDIR/sammich-node/node_modules/node/bin:$PATH"
```

Pictures: `npm run screenshots -- --reporter=dot --list` shows the names, and `-g "<name>"` with `--project` makes only the ones you need. Every throwaway stack gets its own project name and port, and is removed at the end with its volumes. Never use the owner's installation or the connector "Sammich".

## 7. Report

`docs/reports/029-prepare-release.md`, at most 30 lines: result, each criterion with pass or fail, "old section: new place", new files, deviations, open problems.

After two failed attempts at the same problem, stop, commit what works and report it. End your reply with one line: `029 done` or `029 blocked: <reason>`.
