# Report 029: Prepare version 1.0.0

**Result:** done. New README with pictures, contributing, security and changelog files, version 1.0.0, tag check in CI. Nothing was published or tagged.

## Acceptance criteria

1. **Pass.** README 83 lines, CONTRIBUTING 61, SECURITY 13, CHANGELOG 26. Pictures 420 KB.
2. **Pass.** Claims taken from the guides and `STATUS.md`. All three pictures looked at, also enlarged. Invented data only.
3. **Pass.** Script check: 28 relative links and anchors, none broken. Nothing linked to a moved README part.
4. **Pass, with the changes under "Deviations".** Commands run in a fresh copy on throwaway stacks, all removed.
5. **Pass.** Script taken from `ci.yml`: `v1.0.0` passes. `v1.0.1`, `1.0.0` and differing versions (backend or dashboard) fail.
6. **Pass.** `./mvnw verify` 1463 tests. `npm ci`, lint, type check, 359 unit tests, build. Also run: e2e 1896 passed, 48 skipped; 224 screenshots; 383 client tests.

## Old section: new place

- In development: removed. Install: README "Install". Start from the source: CONTRIBUTING.
- Access: tokens, kinds, expiry, password change: self-hosting "Tokens". Script and `SAMMICH_URL`: CONTRIBUTING. Guide links and Open Food Facts: README "Guides".
- Tested platforms: README. Memory: self-hosting "Memory"; load test: CONTRIBUTING. Development: CONTRIBUTING; document links and licence: README.

## New files

`CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md`, `docs/images/today-{phone-light,phone-dark,computer}.png`, this report.

## Deviations

- Phone pictures are cut to 375×667 with `sips`: the full-page ones showed the navigation across the meals and were over 500 KB together.
- The command for a local dashboard build from the old README fails ("The dashboard has no 404.html") because its path has `..`. CONTRIBUTING now uses `${PWD%/backend}`.
- For the run: own ports, project names and `SAMMICH_URL`; `.env` and passwords filled by script; pages checked with `curl`, not a browser.

## Open problems

- Code: `sammich.dashboard.location` with `..` stops the start (`DashboardFiles.load`). Paths with spaces do not work in the documented command.
- `.env.example` still says that Sammich is in development and not to expose it before the first release. Outside this task.
- `SECURITY.md` needs private vulnerability reporting turned on in the GitHub settings. Not checked.
