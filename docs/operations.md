# Operations Guide

How to back up, restore, upgrade and monitor the Personal IT Support Command Center.

## Architecture overview

```
Browser -> localhost:8080 -> proxy (nginx:8080) -> backend (Spring Boot:8080) -> postgres:5432
```

Three containers, all non-root:
- `proxy` (uid 101, nginx): serves the SPA, proxies `/api/`
- `backend` (uid 10001): Spring Boot API
- `postgres` (uid 70, postgres user): PostgreSQL 16

Data is stored in two Docker named volumes:
- `pgdata`: PostgreSQL database files
- `attachments`: uploaded file attachments

## Backup

### Database backup

Dump the PostgreSQL database from the running container:

```bash
docker compose -f infrastructure/docker-compose.yml exec postgres \
  pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --format=custom \
  > backup_$(date +%Y%m%d_%H%M%S).dump
```

On Windows (PowerShell):

```powershell
docker compose -f infrastructure/docker-compose.yml exec postgres `
  pg_dump -U pitscc_app -d pitscc --format=custom `
  > "backup_$(Get-Date -Format 'yyyyMMdd_HHmmss').dump"
```

### Attachments backup

Copy the attachments volume to a local directory:

```bash
docker compose -f infrastructure/docker-compose.yml exec backend \
  tar czf - /var/lib/pitscc/attachments \
  > attachments_$(date +%Y%m%d_%H%M%S).tar.gz
```

### Full backup

Back up both the database and attachments together. Store backups offsite or on a separate volume.

## Restore

### Database restore

Stop the backend first to prevent writes during restore:

```bash
docker compose -f infrastructure/docker-compose.yml stop backend
```

Restore the dump:

```bash
docker compose -f infrastructure/docker-compose.yml exec -T postgres \
  pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists \
  < backup_20261225_120000.dump
```

Start the backend:

```bash
docker compose -f infrastructure/docker-compose.yml start backend
```

### Attachments restore

```bash
docker compose -f infrastructure/docker-compose.yml exec -T backend \
  tar xzf - -C / < attachments_20261225_120000.tar.gz
```

## Upgrade

### Standard upgrade

1. Pull or checkout the new version
2. Back up the database and attachments
3. Rebuild and restart:

```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml up -d --build
```

Flyway runs database migrations automatically on startup. The backend will not start if a migration fails.

### Rollback

If the upgrade fails:

1. Stop the stack: `docker compose -f infrastructure/docker-compose.yml down`
2. Restore the database from backup
3. Checkout the previous version
4. Rebuild and start

## Monitoring

### Health check

The backend exposes a health endpoint:

```bash
curl http://localhost:8080/api/v1/health
# {"status":"UP"}
```

Docker Compose uses this endpoint for container health checks (10-second interval, 12 retries, 30-second start period).

### Container status

```bash
docker compose -f infrastructure/docker-compose.yml ps
```

All three services should show `Up` and `healthy`.

### Logs

View logs for all services:

```bash
docker compose -f infrastructure/docker-compose.yml logs -f
```

View logs for a specific service:

```bash
docker compose -f infrastructure/docker-compose.yml logs -f backend
docker compose -f infrastructure/docker-compose.yml logs -f postgres
docker compose -f infrastructure/docker-compose.yml logs -f proxy
```

### Database size

```bash
docker compose -f infrastructure/docker-compose.yml exec postgres \
  psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -c "SELECT pg_size_pretty(pg_database_size(current_database()));"
```

### Attachment volume usage

```bash
docker compose -f infrastructure/docker-compose.yml exec backend \
  du -sh /var/lib/pitscc/attachments
```

## Security considerations

- The proxy binds to `127.0.0.1` only. It is not reachable from other machines.
- TLS is not configured. For external access, place a TLS-terminating reverse proxy in front.
- The backend and database containers do not publish ports on the host.
- All containers run as non-root with `cap_drop: [ALL]` and `no-new-privileges`.
- Containers use read-only root filesystems with `tmpfs` for `/tmp`.
- Secrets are passed through environment variables from `.env` (never committed).

## OCR configuration (optional)

The photo text extraction feature uses Tesseract for local OCR. It is optional: the application works without it, but the "Read text" button will be unavailable.

### Installing Tesseract

**Ubuntu/Debian:**

```bash
apt-get install tesseract-ocr tesseract-ocr-por
```

**Windows:**

Download the installer from https://github.com/UB-Mannheim/tesseract/wiki and add the language data files.

**Docker:** Add Tesseract to the backend Dockerfile if you want OCR in the container:

```dockerfile
RUN apt-get update && apt-get install -y tesseract-ocr tesseract-ocr-por && rm -rf /var/lib/apt/lists/*
```

### Configuration

| Variable | Purpose | Default |
|---|---|---|
| `app.ocr.data-path` | Path to the `tessdata` directory | System default |
| `app.ocr.language` | Languages for OCR (Tesseract codes, `+` separated) | `eng+por` |

The OCR runs entirely on the server. Photos are never sent to any external service.

## Scheduled maintenance

| Task | Frequency | How |
|---|---|---|
| Database backup | Daily | `pg_dump` (see above) |
| Attachments backup | Weekly or after bulk uploads | `tar` (see above) |
| Check disk usage | Monthly | Database size + attachment volume |
| Review logs for errors | Weekly | `docker compose logs` |
| Update base images | Quarterly | Rebuild with `--pull` |

## Stopping and starting

Stop (data persists in volumes):

```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml down
```

Start again:

```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml up -d
```

Remove volumes (destroys all data):

```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml down -v
```
