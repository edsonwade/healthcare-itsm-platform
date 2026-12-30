# Installation Guide

How to install and run the Personal IT Support Command Center (PITSCC).

## Prerequisites

| Tool | Version | Purpose |
|---|---|---|
| Docker + Docker Compose | Recent stable release | Runs the full stack |
| Java (JDK) | 21+ | Backend development |
| Node.js | 20 LTS+ | Frontend development |
| Maven | Not required (the project ships `mvnw`) | — |

For Docker-only deployment, only Docker is needed.

## Quick start (Docker)

The Docker stack runs three containers as non-root users:

| Service | Image | Role |
|---|---|---|
| `proxy` | nginx (unprivileged) | Serves the SPA, proxies `/api/` to the backend |
| `backend` | JRE 21 | Spring Boot API |
| `postgres` | PostgreSQL 16 Alpine | Database |

### 1. Create the environment file

Copy the template and set the database password:

```bash
cp .env.example .env
```

Open `.env` and set `POSTGRES_PASSWORD` to a long random value.
Generate one in PowerShell:

```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(24))
```

Or in bash:

```bash
openssl rand -base64 24
```

### 2. Build and start

From the repository root:

```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml up -d --build
```

### 3. Verify

```bash
curl http://localhost:8080/api/v1/health
# {"status":"UP"}
```

Open http://localhost:8080 in a browser. The application is ready.

### 4. Load demonstration data

Start the backend with the `demo` profile to load sample tickets, investigations, resolutions and articles:

In `.env`, add or change:

```
SPRING_PROFILES_ACTIVE=docker,demo
```

Then restart:

```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml up -d
```

The demo data is fictitious and contains no real EasyVista data.

### 5. Stop

```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml down
```

Data persists in the named volumes `pgdata` and `attachments`.

## Development setup

### Backend

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

The backend starts on port 8080. API docs are available at http://localhost:8080/api/docs (Springdoc OpenAPI UI).

### Frontend

```bash
cd frontend
npm ci
npm run dev
```

The Vite dev server starts on http://localhost:5173 with hot module replacement.

### Running both together

For development, run the backend and the frontend dev server in separate terminals. The Vite config proxies `/api/` requests to the backend.

## Environment variables

All configuration is through environment variables. See [`.env.example`](../.env.example) for the full list.

| Variable | Purpose | Default |
|---|---|---|
| `APP_HTTP_PORT` | Host port for the proxy (localhost only) | `8080` |
| `POSTGRES_DB` | Database name | `pitscc` |
| `POSTGRES_USER` | Database user | `pitscc_app` |
| `POSTGRES_PASSWORD` | Database password | (required, no default) |
| `APP_TIMEZONE` | Timezone for display and business calendars | `UTC` |
| `SPRING_PROFILES_ACTIVE` | Spring profiles (`docker`, `demo`) | `docker` |
| `APP_BOOTSTRAP_OWNER_USERNAME` | First owner account username | — |
| `APP_BOOTSTRAP_OWNER_PASSWORD` | First owner account password (change forced) | — |
| `APP_ATTACHMENTS_MAX_SIZE` | Maximum attachment size | `10MB` |
| `APP_SLA_EVALUATION_INTERVAL` | SLA recalculation interval (ISO-8601) | `PT1M` |
| `app.ocr.data-path` | Tesseract `tessdata` directory (optional, for OCR) | System default |
| `app.ocr.language` | OCR languages (`+` separated) | `eng+por` |

## Networking

Only the proxy container publishes a port, bound to `127.0.0.1`. The backend and database are not reachable from outside the Docker network.

```
Browser -> localhost:8080 -> proxy (nginx) -> backend:8080 -> postgres:5432
```

TLS termination at the proxy is not configured yet. For production use behind a reverse proxy or load balancer, terminate TLS there.

## Security headers

The nginx proxy sets these headers on every response:

- `Content-Security-Policy`: `default-src 'self'`
- `X-Content-Type-Options`: `nosniff`
- `X-Frame-Options`: `DENY`
- `Referrer-Policy`: `same-origin`
- `Permissions-Policy`: camera, microphone and geolocation disabled

## Troubleshooting

**`POSTGRES_PASSWORD` not set**: Docker Compose refuses to start. Set it in `.env`.

**Port 8080 in use**: Change `APP_HTTP_PORT` in `.env`.

**Backend unhealthy**: Check logs with `docker compose -f infrastructure/docker-compose.yml logs backend`. The health check retries 12 times with 10-second intervals (2 minutes total).

**Database connection refused**: Ensure the `postgres` container is healthy: `docker compose -f infrastructure/docker-compose.yml ps`.
