# Sammich

Sammich is an open-source, self-hosted nutrition tracker for one user.

> **Early development.** There is nothing useful to run yet, and there is no authentication.
> Do not expose Sammich to the internet.

## Start

You need Docker with Compose.

1. Copy `.env.example` to `.env`.
2. Set `SAMMICH_DB_PASSWORD` and `SAMMICH_OWNER_PASSWORD`, for example each to its own output of `openssl rand -hex 32`. The owner password needs at least 12 characters.
3. Run `docker compose up --build -d --wait`.

The app listens on `127.0.0.1:8080`. `docker compose ps` shows whether it is healthy.

## Access

Every client needs its own token. Create one with the kind `CLAUDE`, `SHORTCUT` or `WIDGET` and a label of your choice:

```bash
scripts/create-token.sh WIDGET "iPhone widget"
```

The script asks for the owner password and prints the token. It is shown only once, so store it right away. Clients send it as `Authorization: Bearer <token>`.

- `SAMMICH_URL` sets the address of the app, default `http://127.0.0.1:8080`. Use `https://` for any other computer, because the password is sent there.
- Tokens do not expire. `GET /api/v1/tokens` lists them and `DELETE /api/v1/tokens/{id}` revokes one. Both need a session, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
- Changing the owner password does not end sessions or revoke tokens.

## Development

You need JDK 25 and a running Docker. In `backend/`:

- `./mvnw verify` builds the project and runs all tests.
- `./mvnw spring-boot:test-run` starts the app with a throwaway database.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the design.

## Licence

[AGPL-3.0](LICENSE)
