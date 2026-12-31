# Contributing to Sammich

Contributions are welcome. By contributing, you agree that your contribution is licensed under [AGPL-3.0](LICENSE).

The contracts of the API, the MCP tools and the database are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). They are binding. [docs/INDEX.md](docs/INDEX.md) lists all documents. Code, comments and documents are in English. Use only invented data, and never real meals, tokens or passwords.

## Start from the source

You need Docker with Compose.

1. Copy `.env.example` to `.env`.
2. Set `SAMMICH_DB_PASSWORD` and `SAMMICH_OWNER_PASSWORD`, for example each to its own output of `openssl rand -hex 32`. The owner password needs at least 12 characters.
3. Run `docker compose up --build -d --wait`.

The app listens on `127.0.0.1:8080`. `docker compose ps` shows whether it is healthy.

Open <http://localhost:8080> for the dashboard and log in with the owner password. It shows what you ate today and what is left. Safari does not keep the login on `http://`, so use another browser on this computer, or HTTPS.

Create tokens on the page **Tokens** of the dashboard. There is also a script, which asks for the owner password and prints the token once:

```bash
scripts/create-token.sh WIDGET "iPhone widget"
```

`SAMMICH_URL` sets the address of the app, default `http://127.0.0.1:8080`. Use `https://` for any other computer, because the password is sent there.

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

To see a local build, start the backend with it, in `backend/`, and open <http://localhost:8080>:

```bash
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--sammich.dashboard.location=file:${PWD%/backend}/dashboard/out/"
```

The path must not contain `..` or spaces.

## Other tests

- Widget and shortcuts: run `node --test` in `clients/ios-widget/`, `clients/ios-shortcuts/` and `clients/android-http-shortcuts/`.
- After a change to a Compose file or to `scripts/create-token.sh`, run `deploy/tests/compare-compose.sh`.
- `scripts/load-test.py` checks a **throwaway** stack under load. It stores thousands of invented meals, so never use it with real data.
