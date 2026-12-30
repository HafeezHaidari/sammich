# Sammich

Sammich is an open-source, self-hosted nutrition tracker for one user.

> **In development.** Sammich has authentication, but there is no release yet.
> The permanent installation works, but its public address has not been tested yet.

## Install

For permanent use on your own machine, with a public address, nightly backups and updates, follow [Install Sammich on your own machine](docs/guides/self-hosting.md).

## Start from the source

You need Docker with Compose.

1. Copy `.env.example` to `.env`.
2. Set `SAMMICH_DB_PASSWORD` and `SAMMICH_OWNER_PASSWORD`, for example each to its own output of `openssl rand -hex 32`. The owner password needs at least 12 characters.
3. Run `docker compose up --build -d --wait`.

The app listens on `127.0.0.1:8080`. `docker compose ps` shows whether it is healthy.

Open <http://localhost:8080> for the dashboard and log in with the owner password. It shows what you ate today and what is left. Safari does not keep the login on `http://`, so use another browser on this computer, or HTTPS.

## Access

Every client needs its own token. Create one with the kind `CLAUDE`, `SHORTCUT` or `WIDGET` and a label of your choice:

```bash
scripts/create-token.sh WIDGET "iPhone widget"
```

The script asks for the owner password and prints the token. It is shown only once, so store it right away. Clients send it as `Authorization: Bearer <token>`.

- `SAMMICH_URL` sets the address of the app, default `http://127.0.0.1:8080`. Use `https://` for any other computer, because the password is sent there.
- Tokens do not expire. `GET /api/v1/tokens` lists them and `DELETE /api/v1/tokens/{id}` revokes one. Both need a session, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
- Changing the owner password does not end sessions or revoke tokens.

To see on your iPhone what is left today, follow [Add the widget to your iPhone](docs/guides/ios-widget.md).

## Memory

Containers have fixed limits without swap: 512 MB for the app and 256 MB for the database. A server with 1 GB should be enough to run both, but not to build the image. That was calculated, not tested. `SAMMICH_APP_MEMORY` in `.env` changes the limit of the app, for example `768m`. Its heap gets 40% of the limit. With less than 320 MB, the app is killed under load.

`scripts/load-test.py` checks a **throwaway** stack under load. It stores thousands of invented meals, so never use it with real data.

## Development

You need JDK 25 and a running Docker. In `backend/`:

- `./mvnw verify` builds the project and runs all tests.
- `./mvnw spring-boot:test-run` starts the app with a throwaway database.

The owner password of `spring-boot:test-run` is random and not shown. To log in, set your own with at least 12 characters in the same terminal first:

```bash
read -rs SAMMICH_OWNER_PASSWORD && export SAMMICH_OWNER_PASSWORD
```

The command waits for the password without showing it. Do not use the password of a real installation.

The dashboard is in `dashboard/` and needs Node 24. Install its dependencies with `npm ci`, then:

- `npm run lint`, `npm run typecheck` and `npm test` check the code.
- `npm run build` writes the static files to `out/`.
- `npm run e2e` tests it in Chromium and WebKit against a stack of its own, which it removes afterwards. Run `npx playwright install chromium webkit` once before.
- `npm run screenshots` writes pictures of every state to `dashboard/screenshots/`, which Git ignores.

To see a local build, start the backend with it and open <http://localhost:8080>:

```bash
./mvnw spring-boot:test-run -Dspring-boot.run.arguments=--sammich.dashboard.location=file:../dashboard/out/
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the design.

## Licence

[AGPL-3.0](LICENSE)
