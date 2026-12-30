# Task 015: Universal deployment and backups

You are a worker on Sammich, a self-hosted nutrition tracker. The app works and runs in 512 MB. This task makes it easy to install permanently on any machine with Docker, reachable over HTTPS, with backups that have been proven to restore.

## 1. Goal and context

Someone with a small server, a mini PC, a Raspberry Pi or a NAS copies one folder, fills in one file and starts Sammich. Nothing assumes a certain device, distribution, hosting company or tunnel. Tailscale Funnel is the recommended way to a public address and runs as a container, so the host needs only Docker. Any other reverse proxy or tunnel works as well.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "Deployment", "Protection against abuse", "Security", "Configuration"
3. `docs/DECISIONS.md`: "Hosting", "Deployment", "Memory"
4. `docs/reports/009-hardening.md`, section "For the deployment", and `docs/reports/012-memory-and-test-setup.md`
5. `compose.yaml`, `.env.example`, `backend/Dockerfile`, `scripts/`
6. Tailscale: [Docker parameters](https://tailscale.com/docs/features/containers/docker/docker-params), [Funnel](https://tailscale.com/docs/features/tailscale-funnel), [key expiry](https://tailscale.com/docs/features/access-control/auth-keys#key-expiry)

## 2. Scope

You may create or change only:

- `deploy/**`
- `scripts/send-image.sh`
- `docs/guides/self-hosting.md`
- `docs/reports/015-deployment.md`

Another worker changes `compose.yaml`, `backend/Dockerfile`, `ci.yml` and `README.md` at the same time. Do not touch them. If they need a change, write it in the report.

Build the following.

**`deploy/`**, complete without the rest of the repository
- `compose.yaml`: `app` from a published image (`SAMMICH_IMAGE`, `SAMMICH_VERSION`), `db`, and `backup`. Same limits and settings as the `compose.yaml` in the root. The app is published only on `127.0.0.1`.
- `compose.funnel.yaml`: adds Tailscale as a container with Funnel on port 443 in front of the app. Userspace networking, no extra rights, no access to the host. Its state is kept in a volume. Login through the link in its log, or with an auth key from a file. The image is pinned to the newest stable version that exists for `amd64` and `arm64`.
- The network has a fixed subnet that can be changed, so that `SAMMICH_TRUSTED_PROXIES` can name exactly the proxy.
- `.env.example` with every setting, required ones first.

**`deploy/sammich.sh`**, one script for daily use, for Bash on common Linux systems and on macOS
- `setup`: creates `.env` with random passwords and mode 600, never overwrites one
- `check`: before the start, 64-bit processor, versions of Docker and Compose, memory, disk, free port, conflicts of the subnet, permissions of the backup folder, Docker starting at boot. After the start, health, public address answering 401 at `/mcp`, the client address the app sees, age of the last backup, and when the Tailscale login expires. Every problem comes with what to do.
- `start`, `stop`, `status`, `logs`
- `update <version>`: backup first, then the new image, then a health check. If that fails, it says how to go back, including the database.
- `backup`: one backup now
- `verify-backup`: restores the newest backup into a temporary database without touching the real one, and compares the number of rows of every table
- `restore <file>`: asks for confirmation, makes a backup of the current state first, then replaces the database

**Backups**
- Every night at a configurable time in `SAMMICH_TIMEZONE`, into `SAMMICH_BACKUP_DIR`. That can be a folder, a USB drive or a network drive.
- A file appears under its final name only when it is complete and readable. Mode 600. The last 14 daily and 8 weekly ones are kept. A failure never deletes older ones.
- `deploy/pull-backups.sh <user@host:folder> <local folder>`: fetches new files over SSH from another computer, never deletes there, and reports if the newest backup is older than 36 hours. The guide shows how to run it daily with cron, systemd and launchd.

**Without a published image**
- `scripts/send-image.sh <user@host>`: finds out the processor of the target over SSH, builds the image locally for it, and loads it there. This works while the repository is private.

**`docs/guides/self-hosting.md`**
- For readers who can use a terminal but do not know Docker well: requirements, installation in numbered steps, Funnel, connecting Claude, backups on a second device, updates, restore, moving to another machine, removal, and a table of common problems.
- Short sections for other ways to a public address: Caddy, nginx, Traefik and Cloudflare Tunnel with an own domain. For each, the needed settings including `SAMMICH_PUBLIC_URL` and `SAMMICH_TRUSTED_PROXIES`.
- A table of what was tested and what should work but was not tested.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above
- `CLAUDE.md`, all rules. Secrets never appear in arguments, output or logs. Nothing in the guide or the scripts names the user's own machines or domains.

## 4. Non-goals

- **Never make anything reachable from the internet, never log in to Tailscale, and never create accounts.** Test Funnel up to the login link. The user does the rest.
- No Kubernetes, Ansible, Helm or installer that needs root
- No automatic updates, monitoring service or notifications
- No encryption of backups. The guide says what they contain.
- No publishing of images, no changes to the repository's visibility

## 5. Acceptance criteria

1. An installation from only the `deploy/` folder works in an empty directory on a fresh Docker host. Use a `docker:dind` container as the host, so that the Mac's own Docker stays untouched.
2. After a hard stop and restart of that whole host, everything is healthy again without any manual step, and the data is there.
3. `sammich.sh check` finds each of these when you cause it: a port in use, a used subnet, too little memory, a missing password, a backup folder without write permission, an old Compose version, a stopped database, and a backup that is too old.
4. The nightly backup runs at the configured time, also with another timezone. Show it with a time a minute ahead.
5. An interrupted backup, a full disk and a stopped database leave no broken file under a final name, keep the older ones, and are visible in `check`.
6. `verify-backup` succeeds for a good file and fails for a cut one and for one with a missing table. The real database is unchanged.
7. `restore` brings back a deleted meal on the same host, and the data of one host on a second, fresh one. Tokens still work afterwards.
8. `update` to a second image works, and a broken image leads to the described way back, which you follow successfully.
9. `pull-backups.sh` works against an SSH server in a container, also a second time, after an interruption, and with an outdated backup.
10. `send-image.sh` works for `arm64` and `amd64` targets.
11. With `compose.funnel.yaml`, the Tailscale container starts without extra rights and shows a login link. The configuration for Funnel is valid, checked with the tools of its image. Without a login, the app still works locally.
12. With a small test proxy in place of Tailscale at the same address, the app sees the real client address, and forged `X-Forwarded-For` entries have no effect.
13. A second proxy on the host, configured as in the guide for Caddy, works with the documented settings.
14. A script compares the settings of `app` and `db` in `deploy/compose.yaml` with the root `compose.yaml` and lists the intended differences.
15. `shellcheck` reports nothing. All scripts run with Bash 3.2 and 5.
16. Following the guide literally from the first to the last step works. Note every place where you needed knowledge that it does not give, and add it.

## 6. Branch and commands

Work in your own worktree and never change files or the branch in the main checkout or in other worktrees:

```bash
git worktree add .claude/worktrees/015-deployment -b task/015-deployment main
```

Use the project name `sammich-deploy-test` and ports from 18100 on for everything outside of the test host. Commit all your work on your branch, including the report. Do not merge or push.

Never print passwords, tokens or keys. Afterwards remove all containers, volumes, networks and images that you created. Keep the worktree.

## 7. Report

Write `docs/reports/015-deployment.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **Steps for the user:** the shortest path from an empty Linux machine to a working public address, as a numbered list, with every click in Tailscale's console
3. **Measurements:** memory of all containers including Tailscale and backup, size of a backup, duration of a restore
4. **Acceptance criteria:** each number with pass or fail and how you checked it
5. **Needed changes in other files,** for example a common base for both Compose files
6. **Not tested:** systems, processors and ways to a public address
7. **Deviations** and **Open problems**

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `015 done` or `015 blocked: <reason>`.
