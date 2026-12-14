# Docker

## Production (fat JAR)

Runs the **production image** built from `Dockerfile` (multi-stage Maven build → `app.jar`).

### Start

```bash
cp .env.example .env
# Edit .env — set MSSQL_SA_PASSWORD and JWT_SECRET

docker compose up --build -d
```

- **DB:** `localhost:1433` — user `sa`, password from `.env`
- **App:** http://localhost:8080
- **Health:** http://localhost:8080/actuator/health
- **Build info:** http://localhost:8080/actuator/info (`build.git-sha`)

### Rebuild after code changes

```bash
docker compose build --no-cache app
docker compose up -d app
```

### Stop

```bash
docker compose down
```

Reset DB data: `docker compose down -v`

---

## Development (live code)

**SQL Server** + **app** (`mvn spring-boot:run` with volume mount). See `docker-compose.dev.yml`.

```bash
docker compose -f docker-compose.dev.yml up --build
```

- **DB:** `localhost:1433` — user `sa`, password `MSSQL_SA_PASSWORD` (or `MSSQL_SA_PASSWORD` in `.env`)
- **App:** http://localhost:8080

```bash
docker compose -f docker-compose.dev.yml down
```

---

## First-time DB setup (both environments)

Create the database and apply schema once (Azure Data Studio, `sqlcmd`, etc.):

1. `CREATE DATABASE simplify_db;`
2. Run `database/complete_schema.sql` then `database/seed_data.sql` against `simplify_db`.

**Note:** If the DB volume already exists, `MSSQL_SA_PASSWORD` must match the password used when the volume was first created.
