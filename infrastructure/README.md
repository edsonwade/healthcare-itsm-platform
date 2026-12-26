# Deployment

Commands are PowerShell 7, run from the project root. **None of them was verified in
TASK-049** (the owner runs all commands).

## Before the first start

1. `Copy-Item .env.example .env` and set `POSTGRES_PASSWORD`.
2. Add to `.env` the first account (used only while no owner exists; you must change the
   password at first sign-in): `APP_BOOTSTRAP_OWNER_USERNAME` and `APP_BOOTSTRAP_OWNER_PASSWORD`.
3. Create the signing key, once:

```powershell
New-Item -ItemType Directory -Force infrastructure\secrets
```

```powershell
[System.Security.Cryptography.ECDsa]::Create([System.Security.Cryptography.ECCurve+NamedCurves]::nistP256).ExportPkcs8PrivateKeyPem() | Set-Content -Encoding ascii infrastructure\secrets\jwt.pem
```

A new key signs everyone out. To keep the key elsewhere, set `APP_JWT_KEY_FILE` in `.env`.
On Linux the file must be readable by user 10001.

## Start

Production:

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml -f infrastructure/docker-compose.prod.yml up -d --build
```

Demo (invented data, separate database). Stop the other stack first, or set another
`APP_HTTP_PORT`:

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml -f infrastructure/docker-compose.demo.yml up -d --build
```

Open http://localhost:8080.

## Tag and push the images

The two application images are named `<prefix>pitscc-backend:<version>` and
`<prefix>pitscc-proxy:<version>` (the proxy image holds the frontend). Without the two
variables they stay local: `pitscc-backend:local`. Use a private repository unless you mean
to publish the application.

Set the registry and the version in the terminal. Docker Hub: `<user>/`. GitHub:
`ghcr.io/<user>/`.

```powershell
$env:APP_IMAGE_PREFIX = "ghcr.io/<user>/"
```

```powershell
$env:APP_VERSION = "0.1.0"
```

Sign in once (for Docker Hub, leave out `ghcr.io`):

```powershell
docker login ghcr.io
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml build proxy backend
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml push proxy backend
```

On another machine, set the same two variables, then use `pull` and `up -d --no-build`
instead of `up -d --build`.

## Backup

Database and attachments are two volumes; back up both together.

```powershell
New-Item -ItemType Directory -Force infrastructure\backups
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml exec -T postgres sh -c 'pg_dump -Fc -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /var/lib/postgresql/data/pitscc.dump'
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml cp postgres:/var/lib/postgresql/data/pitscc.dump infrastructure/backups/pitscc.dump
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml cp backend:/var/lib/pitscc/attachments infrastructure/backups/attachments
```

The dump is written to the database volume because `docker compose cp` cannot read the
in-memory `/tmp`; the next backup overwrites it. Rename each backup with its date, and keep
a copy on another disk. Keep `.env` and the signing key somewhere safe, apart from the backups.

## Restore

This replaces the data in the database. Stop the application first:

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml stop backend
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml cp infrastructure/backups/pitscc.dump postgres:/var/lib/postgresql/data/pitscc.dump
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml exec -T postgres sh -c 'pg_restore --clean --if-exists -U "$POSTGRES_USER" -d "$POSTGRES_DB" /var/lib/postgresql/data/pitscc.dump'
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml start backend
```

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml cp infrastructure/backups/attachments/. backend:/var/lib/pitscc/attachments
```

## Upgrade

Take a backup, update the source, then run the same `up -d --build` command. Database
migrations run at start-up and are not reversible: to go back, restore the backup.
