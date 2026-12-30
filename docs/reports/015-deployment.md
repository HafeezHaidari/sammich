# Report 015: Universal deployment and backups

Sammich can be installed from the folder `deploy/` alone, survives a hard restart of the host, and makes backups that were restored on the same and on another host. **Nothing was made reachable from the internet, and nobody logged in to Tailscale.** Everything after the login link is therefore untested.

## Changes

| File | Content |
|---|---|
| `deploy/compose.yaml` | app from an image, database, backup, network with a fixed subnet |
| `deploy/compose.funnel.yaml` | Tailscale 1.106.6 with Funnel, trusted by the app at its fixed address |
| `deploy/tailscale/serve.json` | configuration for Funnel on port 443 |
| `deploy/.env.example`, `deploy/.gitignore` | all settings, files with secrets |
| `deploy/sammich.sh` | the commands of the task, and `token`, which the task does not name |
| `deploy/backup.sh` | runs in the container `backup`: schedule, backup, check, restore |
| `deploy/pull-backups.sh` | fetches backups from another computer |
| `deploy/create-token.sh` | copy of `scripts/create-token.sh`, because `deploy/` must be complete |
| `deploy/tests/compare-compose.sh` | criterion 14, also compares the copy above |
| `scripts/send-image.sh` | builds and sends the image over SSH |
| `docs/guides/self-hosting.md` | the guide |

## Steps for the user

From an empty 64-bit Linux machine to a public address. `you@server` is a placeholder.

1. Server: install Docker from [docs.docker.com/engine/install](https://docs.docker.com/engine/install/). Then `sudo usermod -aG docker "$USER"`, `sudo systemctl enable --now docker`, log out and in again.
2. Mac, in the repository, after the merge: `scp -r deploy you@server:sammich`
3. Mac: `scripts/send-image.sh you@server`. It prints the version.
4. Server: `cd ~/sammich`, then `./sammich.sh setup --funnel`
5. Server: `nano .env`. Set `SAMMICH_VERSION` to the version from step 3, and check `SAMMICH_TIMEZONE`. Copy `SAMMICH_OWNER_PASSWORD` into the password manager.
6. Server: `./sammich.sh check`, then `./sammich.sh start`. It shows a link.
7. Open the link, log in or create an account, choose **Connect**.
8. [Machines](https://login.tailscale.com/admin/machines): menu **…** of `sammich`, **Disable key expiry**.
9. [DNS](https://login.tailscale.com/admin/dns): turn on MagicDNS if it is off. **HTTPS Certificates**: **Enable HTTPS**, confirm.
10. [Access controls](https://login.tailscale.com/admin/acls): section **Funnel**, **Add Funnel to policy**, save. Skip it if it is already there. **From here on, the login page can be reached from the internet.**
11. Server: `./sammich.sh check` shows the line `SAMMICH_PUBLIC_URL=…`. Put it into `.env`, then `./sammich.sh start` and `./sammich.sh check`. A new address can take 10 minutes.
12. Server, once: `./sammich.sh check --address`. The address must be the one of your internet connection.
13. Mac: set up the daily copy, see "Copies on a second device" in the guide.

The names of the buttons in steps 7 to 10 come from Tailscale's documentation. Step 7 was not in the pages I read and is from memory.

## Measurements

arm64, Docker Desktop with 8 cores. MiB, after the start and little use.

| Container | In use | Highest | Limit |
|---|---|---|---|
| app | 210 | not measured again, 382 in task 012 | 512 |
| db | 33 to 78 | 143, with a restore of a year of data | 256 |
| backup | 2 to 4 | 20 | 128 |
| tailscale, without login | 20 to 55 | 61 | 128 |

Tailscale with a login and traffic will need more. This was not measured.

| | 2 meals | A year: 3,653 meals with 7,303 entries, invented |
|---|---|---|
| Size of a backup | 17 KB | 756 KB |
| `verify-backup` | 0.5 s | 0.8 s |
| `restore`, until the app is healthy | 8 to 14 s | 12 s |

`update` took 8 s with an image that was already there. Everything was healthy 12 s after the restart of the host.

## Acceptance criteria

Test hosts: A = `docker:dind` (Alpine, Docker 29.10, Compose 5.8). B, C, D = Debian 13 with its own packages (Docker 26.1, Compose 2.26). E = the same with systemd. All commands ran as a normal user.

| # | Result | How checked |
|---|---|---|
| 1 | pass | A to D, each from a copy of `deploy/` in an empty folder. Images were loaded, not downloaded, because none is published. |
| 2 | pass | `docker kill` and `docker start` of A with meals, and of E with systemd. All healthy, same data. |
| 3 | pass | Each cause produced on A. For memory: an app limit above the memory of the machine, and a stand-in for `docker` that reports 700 MB. Compose 2.23.3 is refused, 2.24.0 works. |
| 4 | pass | Time set to 06:27 in New York: saved at 06:27:01. An earlier run with a time that was hours away in that timezone did not start. |
| 5 | pass | Container killed during a backup of 1.5 million rows, a full drive, a stopped database. No broken file under a final name, older ones kept, reported by `check`. |
| 6 | pass | Good, cut, and without the table `targets`, the last one with and without its `.rows` file. The hash over all entries was the same before and after. |
| 7 | pass | Deleted meal restored on B. Backup of A restored on the fresh C: the token of A could read and log meals there. |
| 8 | pass | To 0.2.0. Then a broken image that drops a table and deletes all entries: the printed command brought back version and data. |
| 9 | pass | SSH server on B, client with Bash 3.2: first run, second run, transfer that breaks off after 5,000 bytes and its repetition, outdated, empty, unreachable |
| 10 | pass, amd64 emulated | arm64: image sent to B and D and used there. amd64: a host that claims to be amd64 got an amd64 image, which ran under emulation (`uname -m`: `x86_64`). No real amd64 machine was used. |
| 11 | pass | All capabilities dropped except `DAC_OVERRIDE`, no device, no host network, link shown. `tailscale debug localapi POST serve-config` accepts the format of the file and stops only at the missing login; a wrong type is refused as such. The app worked locally. |
| 12 | pass | Caddy at the address of Tailscale. 11 requests, each with two other forged addresses: the app blocked the real one, and no forged one is in the log. |
| 13 | pass | Caddy in the network of host B, with the text of the guide and its own test certificate. Also nginx and Traefik. |
| 14 | pass | `deploy/tests/compare-compose.sh`: only image instead of build, and no `SAMMICH_HTTP_BIND` |
| 15 | pass, with one limit | `shellcheck` reports nothing. All scripts ran with Bash 5. `sammich.sh`, `send-image.sh` and `compare-compose.sh` also ran with 3.2 on macOS, `pull-backups.sh` with 3.2 in a container. `backup.sh` runs only in its container with Bash 5.2, so with 3.2 only its syntax was checked. |
| 16 | partly | Followed on D from step 1 to the login link, then token, `/mcp`, backup, update of the database image and removal. **Not possible:** everything that needs the login, and the connection with Claude. `crontab`, `systemctl --user` and `launchctl` were not run. The systemd files passed `systemd-analyze verify`, the plist passed `plutil`. |

Gaps in the guide found this way and filled: membership in the group `docker`, SSH key without a passphrase, protected folders on macOS, and new files of `deploy/` before an update.

Neither password nor the token was in the output, in the logs of the containers, or in about 38,000 recorded lines of process arguments during `token`, `backup`, `verify-backup`, `stop` and `start`.

## Needed changes in other files

- **`docs/ARCHITECTURE.md`, "Configuration":** `SAMMICH_VERSION`, `SAMMICH_IMAGE`, `SAMMICH_BACKUP_USER`, `SAMMICH_BACKUP_DIR`, `SAMMICH_BACKUP_TIME`, `SAMMICH_NETWORK`, `SAMMICH_TAILSCALE_NAME` and `SAMMICH_TAILSCALE_KEY_FILE` exist only in `deploy/`.
- **`ci.yml`:** run `shellcheck` for `deploy/` and `scripts/`, and `deploy/tests/compare-compose.sh`, so that the two Compose files stay equal.
- **`README.md`:** link to the guide.
- **`docs/guides/test-with-claude.md`:** steps 1 and 5 describe the old tunnel.
- **A common base for both Compose files is not recommended.** `deploy/` must work alone, and `extends` would need a file outside of it. The comparison is enough.
- **`compose.yaml`:** a size limit for the logs of `app` and `db` would be useful in both files. I left it out to keep them equal.

## Not tested

- Tailscale: login, certificate, Funnel, client address through Funnel, auth key against the real service, expiry. The messages of `check` were tested with invented status data. That Funnel passes on the client's address comes from its source code.
- Real devices: Raspberry Pi, NAS, amd64, USB and network drives. A separate drive was a `tmpfs`.
- Ubuntu, Fedora, rootless Docker, Podman
- Let's Encrypt, Cloudflare Tunnel (only its Compose file was parsed), clients with IPv6
- Download of a published image, because there is none
- A machine with 1 GB of memory

## Deviations

1. **Tailscale 1.106.6 instead of 1.106.7.** The newest version has no container image. The tag `stable` still points to 1.104.7.
2. **`TS_BOOT_TIMEOUT` is set, which the documentation does not list.** Without it, the container stops after 60 seconds without a login, and every restart shows a new link. Found in the source and tested.
3. **Tailscale keeps one of the normal rights, `DAC_OVERRIDE`.** Otherwise it could not read an auth key with mode 600.
4. **The client address is tested only with `check --address`,** after a confirmation. The app shows an address only when it blocks it, which stops new logins for 15 minutes.
5. **`update` downloads the image before the backup,** but starts it only after. The app is stopped during the backup, so that no meal is lost when going back.
6. **After a failed update, `.env` names the old version again,** so that one command is enough to go back.
7. **A backup has a second file with the number of rows,** taken in the same snapshot. Later meals therefore do not disturb the comparison. Without it, only missing tables are found.
8. **Backups by hand, before an update and before a restore are kept separately,** the last 10. They do not push out nightly ones.
9. **A mark in the backup folder** prevents backups on the wrong disk when a drive is missing.
10. **The project is called `sammich-server`,** so that it cannot share containers or data with the stack for development.
11. **`SAMMICH_HTTP_BIND` does not exist here.** The architecture demands `127.0.0.1`.
12. **The backup container runs as the user who ran `setup`,** otherwise the files would belong to root and could not be fetched.

## Open problems

- **Whoever can reach the public address can try passwords,** 10 per address in 15 minutes, as described in task 009.
- **Warnings of the daily copy only land in a log.** Notifications were not part of the task.
- **Very old backups on the second device are never deleted.** At this size it does not matter for years.
- **A restore temporarily needs the space of the database twice** on the disk of Docker.
- **If Tailscale does not notice that HTTPS was turned on later,** `docker compose restart tailscale` is needed. The source suggests that it notices.
- Docker's login helper on the development Mac hung during downloads. I used an empty Docker configuration for the tests and changed nothing there. `send-image.sh` can hang for the same reason; restarting Docker Desktop may help.
- All test containers, volumes, networks and images were removed. I also removed `bash:3.2`, which I had downloaded, but I cannot rule out that it was there before. The build cache was kept, because the other worker uses it too.
