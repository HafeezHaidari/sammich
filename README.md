# Sammich

Sammich is an open-source, self-hosted nutrition tracker for one user.

> **Early development.** There is nothing useful to run yet, and there is no authentication.
> Do not expose Sammich to the internet.

## Start

You need Docker with Compose.

1. Copy `.env.example` to `.env`.
2. Set `SAMMICH_DB_PASSWORD`, for example to the output of `openssl rand -hex 32`.
3. Run `docker compose up --build -d --wait`.

The app listens on `127.0.0.1:8080`. `docker compose ps` shows whether it is healthy.

## Development

You need JDK 25 and a running Docker. In `backend/`:

- `./mvnw verify` builds the project and runs all tests.
- `./mvnw spring-boot:test-run` starts the app with a throwaway database.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the design.

## Licence

[AGPL-3.0](LICENSE)
