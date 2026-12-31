# Install Sammich on your own machine

You need about 30 minutes. At the end, Sammich runs all the time, your AI app can reach it, and your data is saved every night.

Commands are typed in a terminal **on the server**, in the folder `sammich`, unless the text says otherwise. `you@server` stands for your user name and the name or IP address of the server.

## Requirements

- A machine that is always on: mini PC, Raspberry Pi 4 or 5, NAS or rented server
- A 64-bit system, at least 1 GB of memory, better 2 GB, and 5 GB of free space
- [Docker](https://docs.docker.com/engine/install/) 25 or newer, with Docker Compose 2.24 or newer
- `bash`, `curl` and `openssl`. Most systems have them. On Debian, Ubuntu and Raspberry Pi OS: `sudo apt install curl openssl`
- Access to the server over SSH, or a keyboard and a screen
- For the address on the internet: a free [Tailscale](https://tailscale.com) account, or [your own domain](#other-ways-to-a-public-address)
- For looking up barcodes: connections from the server to `world.openfoodfacts.org` on port 443. Only the barcode is sent, and everything else works without it.

Your user must be allowed to use Docker. If `docker ps` answers "permission denied", run this, then log out and in again:

```bash
sudo usermod -aG docker "$USER"
```

Members of this group can do everything on the machine, so add only yourself. If `docker ps` says that it cannot connect, start Docker and let it start at every boot:

```bash
sudo systemctl enable --now docker
```

## Installation

**1. Download the files.** On the server, in your home folder. This creates the folder `sammich`:

```bash
curl -fsSL https://github.com/HafeezHaidari/sammich/archive/refs/tags/v1.0.0.tar.gz | tar -xz --strip-components=1 sammich-1.0.0/deploy && mv deploy sammich
```

The [releases](https://github.com/HafeezHaidari/sammich/tags) show whether there is a newer version. Then replace `1.0.0` in both places.

**2. Only if you want to run your own build:** clone the repository on a computer with Docker, and send the image from its main folder. Otherwise, skip this step.

```bash
scripts/send-image.sh you@server
```

The script asks for your SSH password more than once if you have no [SSH key](#make-an-ssh-key). At the end, it prints the version for step 4.

**3. Create the settings.** On the server:

```bash
cd ~/sammich
```

```bash
./sammich.sh setup --funnel
```

Leave out `--funnel` if you do not want to use Tailscale. This creates the file `.env` with random passwords.

**4. Fill in the settings.** Open the file, for example with `nano .env`. Save with Ctrl+O and Enter, leave with Ctrl+X.

- `SAMMICH_VERSION`: `1.0.0`, or the one from step 2
- `SAMMICH_TIMEZONE`: your [timezone](https://en.wikipedia.org/wiki/List_of_tz_database_time_zones), for example `America/New_York`. It decides when a day starts.
- `SAMMICH_BACKUP_DIR`: leave it, or see [Backups](#backups)

Copy `SAMMICH_OWNER_PASSWORD` into your password manager. It is your login.

**5. Check and start.**

```bash
./sammich.sh check
```

```bash
./sammich.sh start
```

If `check` finds a problem, it says what to do. The first start downloads about 400 MB.

Sammich now runs on the server, but no other device can reach it.

## Public address with Tailscale Funnel

Funnel gives you an address such as `https://sammich.tail1234.ts.net`. You do not have to open a port at your router. Tailscale passes the encrypted connection on, and only your server decrypts it.

**From here on, everybody on the internet can reach the login page.** Your data is protected by the passwords and tokens, so keep the long generated ones.

1. `./sammich.sh start` has shown a link to Tailscale. If you do not see it any more, run `./sammich.sh check`. Open the link on any device, log in or create an account, and choose **Connect**.
2. Open [Machines](https://login.tailscale.com/admin/machines). At the device `sammich`, open the menu **…** and choose **Disable key expiry**. Otherwise the address stops working after 180 days.
3. Open [DNS](https://login.tailscale.com/admin/dns). If MagicDNS is off, turn it on. Under **HTTPS Certificates**, choose **Enable HTTPS** and confirm. The name of the device then appears in a public list of certificates.
4. Open [Access controls](https://login.tailscale.com/admin/acls). In the section **Funnel**, choose **Add Funnel to policy** and save. If it is already there, change nothing.
5. On the server, run `./sammich.sh check`. It shows the line with your address. Put it into `.env`, without a `#` in front:

   ```text
   SAMMICH_PUBLIC_URL=https://sammich.tail1234.ts.net
   ```

6. Apply it and check again:

   ```bash
   ./sammich.sh start
   ```

   ```bash
   ./sammich.sh check
   ```

A new address can take 10 minutes until it works everywhere. If it does not work after that, run `docker compose restart tailscale`.

**Test the address once from outside:** `./sammich.sh check --address` shows which address the app sees for you. It must be the one of your internet connection, not one that starts with `10.` or `100.`. The test blocks new logins from your connection for 15 minutes. Tokens and existing logins still work.

**Without the link:** create an [auth key](https://login.tailscale.com/admin/settings/keys) with **Generate auth key**, not reusable. Write it into the file `tailscale-key`, run `chmod 600 tailscale-key`, and set `SAMMICH_TAILSCALE_KEY_FILE=./tailscale-key` in `.env`. After the login, first put a `#` in front of that line, run `./sammich.sh start`, and then delete the file.

## Connect Claude

This is the way with a token. For Claude without one, and for ChatGPT, Gemini and other apps, see [Connect an AI app](connect-ai-apps.md).

1. Create a token:

   ```bash
   ./sammich.sh token ASSISTANT "Claude"
   ```

   It asks for `SAMMICH_OWNER_PASSWORD` from `.env` and does not show what you paste. The token appears only once. Treat it like a password.
2. Open [claude.ai/customize/connectors](https://claude.ai/customize/connectors), choose **Add**, then **Add custom connector**.
3. Address: your public address with `/mcp` at the end, for example `https://sammich.tail1234.ts.net/mcp`. Name: `Sammich`.
4. Choose **API key**, paste the token, and select **Authorization: Bearer** under **Send as**. If there is no **API key**: choose **No sign-in**, open **Request headers**, select `authorization`, and enter `Bearer`, a space, and the token.
5. Choose **Add**. In a new chat, turn on Sammich under **Connectors** and ask: "What have I eaten today?"

## Tokens

Every client needs its own token. Create and revoke them on the page **Tokens** of the dashboard, or create them with `./sammich.sh token` as above. AI apps with OAuth, such as ChatGPT, get theirs when you allow them, see [Connect an AI app](connect-ai-apps.md).

- `ASSISTANT` is the kind for every AI app. `SHORTCUT` and `WIDGET` can do less.
- Clients send the token as `Authorization: Bearer <token>`.
- Tokens that you create do not expire. They work until you revoke them.
- Changing the owner password does not end sessions or revoke tokens.

## Backups

Every night at `SAMMICH_BACKUP_TIME`, a backup is saved in `SAMMICH_BACKUP_DIR`. If the server was off at that time, it is made after the next start.

- The last 14 daily and 8 weekly backups are kept, and the last 10 that you or an update made.
- Each has two files: `.dump` with the data and `.rows` with the number of rows, for checking. Keep both together.
- **They are not encrypted.** They contain all meals, products and targets. They do not contain your password or usable tokens, only fingerprints of the tokens.
- **`.env` is not part of the backup.** Your password manager should have the owner password. A new installation can use new passwords.

Test now and then whether the newest backup can be restored. This does not touch your data:

```bash
./sammich.sh verify-backup
```

**On a USB drive or network drive:** let the system mount it at every boot at a fixed place such as `/mnt/backup`, with the option `nofail` in `/etc/fstab`. Create a folder on it that belongs to your user, set `SAMMICH_BACKUP_DIR` to it, and run `./sammich.sh start`. If the drive is missing later, no backup is written to the wrong disk, and `check` reports it.

### Copies on a second device

A backup on the same machine does not help if that machine breaks or is stolen. Let another computer fetch the files every day. It needs only the file `pull-backups.sh` and SSH.

#### Make an SSH key

On the second computer. The daily copy cannot type a password, so press Enter at the question for a passphrase. Skip the first command if you already have a key without one.

```bash
ssh-keygen -t ed25519
```

```bash
ssh-copy-id you@server
```

#### Fetch once by hand

Copy the script into your home folder and run it. On a Mac, do not use Documents, Desktop or Downloads, because macOS blocks background programs there.

```bash
scp you@server:sammich/pull-backups.sh ~/pull-backups.sh
```

```bash
~/pull-backups.sh you@server:sammich/backups ~/sammich-backups
```

It copies only new files, never deletes any, and warns if the newest backup is older than 36 hours. Use the full path if your backups are in another folder.

#### Fetch every day

Replace `/home/you` or `/Users/you` and `you@server`. Look into the log now and then: warnings appear only there.

**Linux with cron**, for a computer that is always on. Run `crontab -e` and add:

```text
15 7 * * * /home/you/pull-backups.sh you@server:sammich/backups /home/you/sammich-backups >> /home/you/sammich-backups.log 2>&1
```

**Linux with systemd**, which also catches up after the computer was off. Create `~/.config/systemd/user/sammich-backups.service`:

```ini
[Unit]
Description=Fetch the backups of Sammich

[Service]
Type=oneshot
ExecStart=/home/you/pull-backups.sh you@server:sammich/backups /home/you/sammich-backups
```

And `~/.config/systemd/user/sammich-backups.timer`:

```ini
[Unit]
Description=Fetch the backups of Sammich every day

[Timer]
OnCalendar=*-*-* 07:15
Persistent=true

[Install]
WantedBy=timers.target
```

```bash
systemctl --user daemon-reload && systemctl --user enable --now sammich-backups.timer
```

The result is in `journalctl --user -u sammich-backups`. It runs while you are logged in. `sudo loginctl enable-linger "$USER"` makes it run always.

**macOS with launchd**, which catches up when the Mac wakes. Create `~/Library/LaunchAgents/sammich-backups.plist`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
	<key>Label</key>
	<string>sammich-backups</string>
	<key>ProgramArguments</key>
	<array>
		<string>/bin/bash</string>
		<string>/Users/you/pull-backups.sh</string>
		<string>you@server:sammich/backups</string>
		<string>/Users/you/sammich-backups</string>
	</array>
	<key>StartCalendarInterval</key>
	<dict>
		<key>Hour</key>
		<integer>7</integer>
		<key>Minute</key>
		<integer>15</integer>
	</dict>
	<key>StandardOutPath</key>
	<string>/Users/you/sammich-backups.log</string>
	<key>StandardErrorPath</key>
	<string>/Users/you/sammich-backups.log</string>
</dict>
</plist>
```

```bash
launchctl bootstrap "gui/$(id -u)" ~/Library/LaunchAgents/sammich-backups.plist
```

## Daily use

| Command | What it does |
|---|---|
| `./sammich.sh check` | looks for problems and says what to do |
| `./sammich.sh status` | state of all parts |
| `./sammich.sh logs app` | log of the app. End with Ctrl+C. |
| `./sammich.sh backup` | saves the database now |
| `./sammich.sh stop` | stops everything until the next `start`, also after a reboot |
| `./sammich.sh start` | starts everything, also after a change in `.env` |

After a power cut or reboot, everything starts by itself.

## Memory

Containers have fixed limits without swap: 512 MB for the app and 256 MB for the database. A server with 1 GB should be enough to run both, but not to build the image. That was calculated, not tested. `SAMMICH_APP_MEMORY` in `.env` changes the limit of the app, for example `768m`. Its heap gets 40% of the limit. With less than 320 MB, the app is killed under load.

## Updates

```bash
./sammich.sh update 1.1.0
```

The script gets the new version, stops the app, saves the database, and starts the new version. If that does not work, it prints the command that brings back the old version with its data.

`1.1.0` stands for the new version. The [changelog](../../CHANGELOG.md) says what is new.

If you send the images yourself, run `scripts/send-image.sh you@server` first. It prints the version.

A new version can also bring new files in `deploy`. Before the update, put them over the old ones, on the server and with the new version in both places. Your `.env` and your backups stay.

```bash
curl -fsSL https://github.com/HafeezHaidari/sammich/archive/refs/tags/v1.1.0.tar.gz | tar -xz --strip-components=2 -C ~/sammich sammich-1.1.0/deploy
```

The database and Tailscale get security updates too. A few times a year, and together with the updates of your system:

```bash
docker compose pull db backup && ./sammich.sh start
```

## Restore a backup

```bash
ls backups
```

```bash
./sammich.sh restore backups/sammich-20261230T023000Z-nightly.dump
```

The time in the name is UTC. The script checks the file, saves the current state, and replaces the database. Tokens from that time work again, also ones that you revoked later.

## Move to another machine

1. On the old machine: `./sammich.sh backup`, then `./sammich.sh stop`.
2. With Tailscale: remove the old device under [Machines](https://login.tailscale.com/admin/machines). The new one then gets the same name, and your clients keep working.
3. Install Sammich on the new machine, up to `./sammich.sh start`. Use the same version.
4. Copy the newest `.dump` and its `.rows` file into the folder `sammich/backups` on the new machine.
5. There: `./sammich.sh restore backups/<file>.dump`
6. Set up the public address and the daily copy. If you use a new owner password, save it.
7. Test everything, then remove Sammich from the old machine.

## Remove Sammich

**This deletes all your meals.** Copy the folder `backups` to another place first if you want to keep them.

```bash
docker compose down --volumes --rmi all
```

Then delete the folder `sammich`, remove the connector in Claude, and remove the device under [Machines](https://login.tailscale.com/admin/machines).

## Other ways to a public address

You need a domain that points to your server, and port 443 open to the internet, except with Cloudflare Tunnel. In `.env`, `COMPOSE_FILE` must not contain `compose.funnel.yaml`.

Two settings matter for all of them:

- `SAMMICH_PUBLIC_URL`: your address, for example `https://sammich.example.com`
- `SAMMICH_TRUSTED_PROXIES`: the address from which the proxy connects to the app. Without it, strangers can block your login. If you change `SAMMICH_NETWORK`, change this too.

The proxy must replace the header `X-Forwarded-For` or append to it. All examples do. After each change, run `./sammich.sh start`, then `./sammich.sh check` and once `./sammich.sh check --address`.

If you already have a proxy on another machine, it cannot reach the app, because the app listens only on its own machine. Put a proxy or tunnel on the same machine.

### Caddy, installed on the server

Gets its certificate by itself. In `/etc/caddy/Caddyfile`:

```text
sammich.example.com {
	reverse_proxy 127.0.0.1:8080
}
```

In `.env`:

```text
SAMMICH_PUBLIC_URL=https://sammich.example.com
SAMMICH_TRUSTED_PROXIES=10.213.47.1
```

### nginx, installed on the server

You need a certificate, for example from [Certbot](https://certbot.eff.org). The settings in `.env` are the same as for Caddy.

```nginx
server {
	listen 443 ssl;
	server_name sammich.example.com;
	ssl_certificate /etc/letsencrypt/live/sammich.example.com/fullchain.pem;
	ssl_certificate_key /etc/letsencrypt/live/sammich.example.com/privkey.pem;

	location / {
		proxy_pass http://127.0.0.1:8080;
		proxy_set_header Host $host;
		proxy_set_header X-Forwarded-For $remote_addr;
	}
}
```

### Traefik, as a container

Create `compose.traefik.yaml` in the folder `sammich`, with your e-mail address for Let's Encrypt:

```yaml
services:
  traefik:
    image: traefik:v3
    restart: unless-stopped
    command:
      - --entrypoints.websecure.address=:443
      - --providers.file.filename=/etc/traefik/sammich.yaml
      - --certificatesresolvers.letsencrypt.acme.email=you@example.com
      - --certificatesresolvers.letsencrypt.acme.storage=/acme/acme.json
      - --certificatesresolvers.letsencrypt.acme.tlschallenge=true
    ports:
      - "443:443"
    volumes:
      - ./traefik.yaml:/etc/traefik/sammich.yaml:ro
      - traefik-acme:/acme
    networks:
      default:
        ipv4_address: ${SAMMICH_NETWORK:-10.213.47}.3

volumes:
  traefik-acme:
```

And `traefik.yaml`:

```yaml
http:
  routers:
    sammich:
      rule: Host(`sammich.example.com`)
      entryPoints: [websecure]
      service: sammich
      tls:
        certResolver: letsencrypt
  services:
    sammich:
      loadBalancer:
        servers:
          - url: http://app:8080
```

In `.env`:

```text
COMPOSE_FILE=compose.yaml:compose.traefik.yaml
SAMMICH_PUBLIC_URL=https://sammich.example.com
SAMMICH_TRUSTED_PROXIES=10.213.47.3
```

Clients with IPv6 can all appear with the address `10.213.47.1`, because Docker translates them. They then share one limit for failed logins.

### Cloudflare Tunnel, as a container

Needs no open port, but the domain must be managed by Cloudflare. Cloudflare can read the traffic.

1. In Cloudflare's dashboard, create a tunnel of the type **Cloudflared**. Give it the public hostname `sammich.example.com` with the service `http://app:8080`.
2. Write its token into the file `cloudflared-token` in the folder `sammich`. The container runs as another user, so that user must be able to read it: `chmod 644 cloudflared-token`. Protect the folder instead: `chmod 700 ~/sammich`.
3. Create `compose.cloudflared.yaml`:

   ```yaml
   services:
     cloudflared:
       image: cloudflare/cloudflared:2026.12.2
       restart: unless-stopped
       command: tunnel --no-autoupdate run
       environment:
         TUNNEL_TOKEN_FILE: /run/cloudflared-token
       volumes:
         - ./cloudflared-token:/run/cloudflared-token:ro
       networks:
         default:
           ipv4_address: ${SAMMICH_NETWORK:-10.213.47}.3
   ```

4. In `.env`:

   ```text
   COMPOSE_FILE=compose.yaml:compose.cloudflared.yaml
   SAMMICH_PUBLIC_URL=https://sammich.example.com
   SAMMICH_TRUSTED_PROXIES=10.213.47.3
   ```

## Common problems

Always run `./sammich.sh check` first.

| Problem | Reason and help |
|---|---|
| "permission denied" for `docker` | Your user may not use Docker, see [Requirements](#requirements). Log out and in again after the change. |
| `scripts/send-image.sh` cannot use Docker over SSH | The same reason, on the server. |
| "denied" or "manifest unknown" while downloading | There is no published image with this version. Check `SAMMICH_VERSION`, or send the image. |
| "exec format error" in the log | The image is for another processor. Send it again with `scripts/send-image.sh`. |
| The app stops again and again | `./sammich.sh logs app` names the reason, for example an invalid timezone or a password with fewer than 12 characters. |
| "password authentication failed" in the log | `SAMMICH_DB_PASSWORD` was changed after the first start. Put the old one back. |
| `setup` says that there is already a database | An older installation left its data. Put its `.env` back, or [remove](#remove-sammich) it. |
| Docker cannot limit memory (Raspberry Pi) | Add `cgroup_enable=memory cgroup_memory=1` to the end of the line in `/boot/firmware/cmdline.txt` and reboot. |
| The public address does not work | Wait 10 minutes. Check the four steps in Tailscale. Then `docker compose restart tailscale`. |
| The address is `sammich-1…` instead of `sammich…` | An old device has the name. Remove it under Machines, rename the new one there, and change `SAMMICH_PUBLIC_URL`. |
| An AI app cannot connect | The address must end in `/mcp`, and the token must be of the kind `ASSISTANT`. |
| "Too many failed attempts" at the login | Wait 15 minutes. If it happens often, a client may use an old token, or `SAMMICH_TRUSTED_PROXIES` is wrong. |
| No backup, although the folder is on a drive | The drive is not mounted, or the folder does not belong to your user. `check` says which. |
| The days start at the wrong time | Change `SAMMICH_TIMEZONE`, then `./sammich.sh start`. Meals already logged keep their day. |

## What was tested

On 2026-12-30, with Docker hosts that ran as containers on a Mac with an ARM processor, and not on real devices unless the table says so.

| | Tested | Should work, not tested |
|---|---|---|
| Server | Alpine Linux with Docker 29.10 and Compose 5.8, Debian 13 with Docker 26.1 and Compose 2.26 from its own packages, Compose 2.24.0 | Ubuntu, Raspberry Pi OS, Fedora, NAS systems, rootless Docker, Podman |
| Mac as a server | `setup`, `check`, `start` with Docker Desktop | permanent use |
| Processor | arm64. amd64 only emulated. | real amd64 machines, Raspberry Pi |
| Start at boot | hard stop and restart of whole Docker hosts, one of them with systemd | a real power cut |
| Tailscale | container, link for the login, valid configuration, correct client address with a stand-in. On one real installation: Claude reached the public address, also from a phone on mobile data. | login with an auth key |
| Other proxies | Caddy, nginx and Traefik with their own test certificates | certificates from Let's Encrypt, Cloudflare Tunnel |
| Backups | local folder, separate drive, full and missing drive, copies over SSH | USB and network drives, the daily jobs of cron, systemd and launchd |
