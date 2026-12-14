# S-IMPLIFY Server (Phase 2) — Java Backend Operational Runbook

> **Classification:** Internal — Operations / Engineering
> **Scope:** `s-implify-server-phase2` Spring Boot REST backend (all environments)

**Conventions used in this document**

| Tag | Meaning |
|-----|---------|
| **[V] Verified** | Confirmed directly from a file in this repository (file named in the text). |
| **[A] Assumption** | Reasonable inference not directly provable from the repository. Validate before relying on it. |
| **[R] Recommendation** | Suggested improvement. **Not implemented** by this document. |
| **[TO BE CONFIRMED]** | Information that lives outside the repository (Azure portal, GitHub settings, org policy). |

> **Security note:** This runbook intentionally contains **no** passwords, tokens, keys, subscription IDs, or full connection strings. Placeholders such as `<DB_PASSWORD>` must be supplied from the approved secret store at run time.

---

## Table of Contents

1. [Document Control](#1-document-control)
2. [Application Overview](#2-application-overview)
3. [System Architecture](#3-system-architecture)
4. [Project Structure](#4-project-structure)
5. [Environment Configuration](#5-environment-configuration)
6. [Development Environment Setup](#6-development-environment-setup)
7. [Build and Packaging](#7-build-and-packaging)
8. [Application Startup and Shutdown](#8-application-startup-and-shutdown)
9. [Database Management](#9-database-management)
10. [API Documentation](#10-api-documentation)
11. [Security](#11-security)
12. [Azure DevOps CI/CD (and what is actually used)](#12-azure-devops-cicd-and-what-is-actually-used)
13. [Deployment and Hosting](#13-deployment-and-hosting)
14. [Production Deployment Procedure](#14-production-deployment-procedure)
15. [Rollback and Recovery](#15-rollback-and-recovery)
16. [Logging and Monitoring](#16-logging-and-monitoring)
17. [JVM and Performance Management](#17-jvm-and-performance-management)
18. [Troubleshooting](#18-troubleshooting)
19. [Incident Management](#19-incident-management)
20. [Backup and Disaster Recovery](#20-backup-and-disaster-recovery)
21. [Routine Maintenance](#21-routine-maintenance)
22. [Operational Command Reference](#22-operational-command-reference)
23. [Roles and Responsibilities](#23-roles-and-responsibilities)
24. [Known Gaps and Recommendations](#24-known-gaps-and-recommendations)
25. [References](#25-references)

---

## 1. Document Control

| Field | Value |
|-------|-------|
| Document title | S-IMPLIFY Server (Phase 2) — Java Backend Operational Runbook |
| File | `docs/JAVA_BACKEND_OPERATIONAL_RUNBOOK.md` |
| Version | 1.0 (initial release) |
| Date | 2026-10-30 |
| Status | Draft — pending operations review |
| Source of truth | Repository `s-implify-server-phase2`, branch `dev` at time of writing |
| Author | Generated from repository analysis |
| Document owner | [TO BE CONFIRMED] |
| Reviewer / approver | [TO BE CONFIRMED] |
| Review cadence | [R] Every release, and at least quarterly |

**Revision history**

| Version | Date | Change | Author |
|---------|------|--------|--------|
| 1.0 | 2026-10-30 | Initial runbook from repository analysis | — |

**Verification limits.** This document was produced by static analysis of the repository and its local Docker environment. Azure portal state, GitHub repository/environment settings, and live production behaviour were **not** inspected; items depending on them are marked **[TO BE CONFIRMED]**.

---

## 2. Application Overview

### 2.1 Purpose

**[V]** (`README.md`, controllers, `database/docs/*`) The application is a multi-tenant REST backend for K-12 district analytics. It ingests district data sheets and serves analytic/aggregate endpoints to an Angular frontend:

- **Growth sheets** (student growth per subject/quarter), with accountability grades from configurable cut points.
- **Student mobility** (quarter-over-quarter student movement).
- **CCMR**, **attendance** (campus and individual), **student standards**, and **teacher assessment (TTESS)** uploads.
- **Master data**: states, districts, campuses, grades, subjects, academic years, district quarters, teachers, users, roles.
- **Authentication** with role switching (`SuperAdmin`, `DistrictAdmin`, `Principal`, `Teacher`).

### 2.2 Technology Stack and Versions

| Layer | Technology | Version | Source |
|-------|-----------|---------|--------|
| Language / runtime | Java (Eclipse Temurin) | **25** | `pom.xml`, `Dockerfile`, CI |
| Framework | Spring Boot | **4.1.0** | `pom.xml` (parent) |
| ORM | Spring Data JPA / Hibernate | Boot-managed (Hibernate 7.x) | `pom.xml` |
| JDBC driver | Microsoft `mssql-jdbc` | Boot-managed | `pom.xml` |
| Connection pool | HikariCP | Boot-managed; `maximum-pool-size=10` | `application.properties` |
| Security | Spring Security, BCrypt | Boot-managed | `SecurityConfig.java` |
| JWT | jjwt (`api`/`impl`/`jackson`) | **0.12.5** | `pom.xml` |
| API docs | springdoc-openapi (Swagger UI) | **3.0.2** | `pom.xml` |
| Excel | Apache POI (`poi-ooxml`) | **5.2.5** | `pom.xml` |
| Mail | Spring Mail (SMTP, Hostinger) | Boot-managed | `application.properties` |
| Actuator | Spring Boot Actuator | Boot-managed | `pom.xml` |
| Build tool | Apache Maven | [A] 3.9.x (installed via `apt` in image; not pinned) | `Dockerfile` |
| Database | Microsoft SQL Server | 2022 (local Docker); Azure SQL (cloud) | `docker-compose.yml`, `azure-setup.sh` |
| Container | Docker multi-stage (`eclipse-temurin:25-jdk-jammy`) | — | `Dockerfile` |
| Hosting | Azure Container Apps + Azure Container Registry | — | `azure-setup.sh`, workflows |
| CI/CD | **GitHub Actions** | — | `.github/workflows/*.yml` |
| Artifact | `s-implify-server-phase2-1.0.0.jar` (executable fat JAR) | 1.0.0 | `pom.xml`, `Dockerfile` |

> **[V] Discrepancy:** `Dockerfile` header comment says "Spring Boot 4.0.6"; `pom.xml` is **4.1.0**. The `pom.xml` is authoritative.

### 2.3 Code Metrics **[V]**

262 Java source files: 29 controllers, 47 services, 55 repositories, 33 entities, 89 DTOs, 8 config classes. **No `src/test` directory exists** (see §24).

### 2.4 Environments

| Environment | Branch | Container App | Database | Deploy trigger | Status |
|-------------|--------|---------------|----------|----------------|--------|
| Local (Maven) | any | n/a | local SQL Server `simplify_db` | manual | **[V]** |
| Local (Docker prod-like) | any | `simplify-app-prod` (compose) | `simplify-sqlserver-prod` | manual | **[V]** |
| Local (Docker dev) | any | `simplify-app` (compose dev) | `simplify-sqlserver` | manual | **[V]** |
| **Dev** | `dev` | `simplify-server-dev` | Azure SQL `simplify_dev_db` | push to `dev` | **[V]** |
| **QA** | — | `simplify-server-qa` | Azure SQL `simplify_qa_db` | manual dropdown (**defective — see §24 P1-1**) | **[V]** |
| **Production** | `prod` | `simplify-server-prod` | Azure SQL `simplify_prod_db` | push to `prod` or manual | **[V]** |

Public hostnames: production API host is referenced by operators as `api.s-implify.tech`, the frontend as `s-implify.tech` / `www.s-implify.tech` (the latter two appear in `application-prod.properties` and comments). The API hostname itself is **not in the repository** — **[TO BE CONFIRMED]** DNS/custom-domain/TLS configuration.

---

## 3. System Architecture

### 3.1 Runtime Architecture

```mermaid
flowchart LR
    U["Users (browser)"] --> FE["Angular SPA<br/>Azure Static Web Apps [A]"]
    FE -->|"HTTPS + Bearer JWT"| ING["Azure Container Apps Ingress<br/>(240 s request limit)"]
    subgraph ACA["Azure Container Apps Environment: simplify-env"]
        ING --> APP["Spring Boot 4.1 / Java 25<br/>simplify-server-prod<br/>port 8080"]
    end
    APP -->|"JDBC / TLS 1433<br/>HikariCP max 10"| SQL[("Azure SQL Database<br/>simplify_prod_db")]
    APP -->|"SMTP 465 SSL"| SMTP["Hostinger SMTP<br/>(password-reset email)"]
    APP -.->|"stdout/stderr"| LAW["Log Analytics<br/>simplify-logs"]
    ACR["Azure Container Registry<br/>simplifyacrshahid2026"] -->|"image pull"| APP
```

### 3.2 Internal Component View

```mermaid
flowchart TB
    REQ["HTTP request"] --> CORS["CORS (app.cors.allowed-origins)"]
    CORS --> JWTF["JwtAuthenticationFilter<br/>(parses Bearer token)"]
    JWTF --> SEC["SecurityFilterChain<br/>(permitAll vs authenticated)"]
    SEC --> CTRL["29 REST Controllers<br/>+ GlobalExceptionHandler"]
    CTRL --> SVC["Services (@Transactional)"]
    SVC --> REPO["Spring Data JPA repos<br/>+ JdbcTemplate batch writes"]
    REPO --> DB[("SQL Server")]
    CTRL -->|"upload endpoints"| WRK["GrowthSheetUploadWorker<br/>uploadTaskExecutor<br/>core 1 / max 2 / queue 10"]
    WRK --> TMP["Temp dir: ${java.io.tmpdir}/simplify-uploads<br/>(ephemeral container disk)"]
    WRK --> SVC
```

### 3.3 Asynchronous Growth-Sheet Upload Flow **[V]**

```mermaid
sequenceDiagram
    participant C as Client
    participant API as GrowthSheetUploadController
    participant S as GrowthSheetUploadService
    participant W as Upload Worker (pool 1-2, queue 10)
    participant DB as SQL Server
    C->>API: POST /api/growth-sheet/upload (multipart, up to 50 MB)
    API->>S: validateRequest + submitUpload
    S->>S: stage file in temp dir
    S->>DB: insert GrowthSheetUploads (Status=Processing)
    S->>W: enqueue job
    alt queue full
        W-->>API: rejected
        API-->>C: HTTP 503 ("busy")
    else accepted
        API-->>C: HTTP 202 + uploadId
    end
    W->>DB: upsert Teachers, insert Students, batch insert StudentGrowthRecords
    W->>DB: Status=Completed or Failed (REQUIRES_NEW)
    C->>API: GET /api/growth-sheet/upload/{uploadId} (poll)
```

### 3.4 Deployment Topology (as provisioned by `azure-setup.sh`) **[V]**

| Resource | Name | Notes |
|----------|------|-------|
| Resource group | `rg-simplify` | Region `westus2` (script) |
| Container registry | `simplifyacrshahid2026` | Pre-existing |
| Container Apps environment | `simplify-env` | Pre-existing |
| Log Analytics workspace | `simplify-logs` | Pre-existing |
| Azure SQL logical server | `simplify-sql-<random>` | One server hosts **all three** DBs |
| Databases | `simplify_dev_db`, `simplify_qa_db`, `simplify_prod_db` | Serverless GP Gen5, 1 vCore max, min 0.5, auto-pause 60 min, backup redundancy **Local** |
| Container Apps | `simplify-server-dev` / `-qa` / `-prod` | script default: 0.5 vCPU, 1.0 GiB, min replicas **0**, max **1** |

> **[TO BE CONFIRMED]** Whether production was later scaled beyond the script defaults (replicas, CPU, memory, SKU, backup redundancy, geo-replication).

---

## 4. Project Structure

```text
s-implify-server-phase2/
├── pom.xml                         # Maven build (Boot 4.1.0, Java 25)
├── Dockerfile                      # Prod multi-stage image
├── Dockerfile.dev                  # Dev image (JDK + Maven, source mounted)
├── docker-compose.yml              # Prod-like: SQL Server 2022 + app
├── docker-compose.dev.yml          # Dev: live-reload via mvn spring-boot:run
├── .env.example                    # Template of required variables (keys only)
├── azure-setup.sh                  # One-time Azure provisioning script
├── DOCKER.md / README.md           # Existing developer docs
├── .github/workflows/
│   ├── deploy-azure.yml            # Dev/QA pipeline
│   └── deploy-prod.yml             # Production pipeline (OIDC)
├── database/
│   ├── complete_schema.sql         # Full schema (~980 lines) — manual apply
│   ├── seed_data.sql               # MERGE-based reference/seed data
│   ├── optimize_student_mobility_indexes.sql
│   ├── drop_all_tables.sql         # DESTRUCTIVE
│   └── docs/                       # Schema/upload/rollback/readiness notes
├── docs/                           # (this runbook)
└── src/main/
    ├── java/com/simplify/
    │   ├── SimplifyApplication.java
    │   ├── config/                 # Security, JWT, CORS, OpenAPI, upload worker
    │   ├── controller/             # 29 REST controllers + GlobalExceptionHandler
    │   ├── service/                # 47 services (auth, growth, mobility, uploads, ...)
    │   ├── repository/             # 55 Spring Data repositories
    │   ├── entity/                 # 33 JPA entities
    │   └── dto/                    # 89 request/response DTOs
    └── resources/
        ├── application.properties
        └── application-prod.properties
```

**Not present [V]:** `src/test`, `logback*.xml`/`log4j2*.xml`, Kubernetes/Helm/Terraform/Bicep files, `azure-pipelines.yml`, `application-dev.properties` / `application-qa.properties` (the `dev` and `qa` profiles therefore run on base `application.properties` plus environment variables; `application-dev.properties` is git-ignored).

---

## 5. Environment Configuration

### 5.1 Configuration Precedence

Spring Boot relaxed binding: **environment variable** → profile file (`application-<profile>.properties`) → `application.properties`. Container App environment variables therefore override file values.

### 5.2 Environment Variables **[V]**

| Variable | Required | Purpose | Default in repo | Secret? |
|----------|----------|---------|-----------------|---------|
| `SPRING_PROFILES_ACTIVE` | Yes (cloud) | `dev` / `qa` / `prod`. Dockerfile defaults to `prod`. | `prod` (image) | No |
| `SPRING_DATASOURCE_URL` | Yes | JDBC URL | localhost (base file) | **Yes** (treat as sensitive) |
| `SPRING_DATASOURCE_USERNAME` | Yes | DB login | local value in base file | Sensitive |
| `SPRING_DATASOURCE_PASSWORD` | Yes | DB password | **hard-coded local value in base file** (see §24 P0-3) | **Yes** |
| `JWT_SECRET` | Yes | HS-signing key (≥256-bit) | **well-known fallback in base file** (see §24 P0-3) | **Yes** |
| `APP_CORS_ALLOWED_ORIGINS` | Yes | Comma-separated frontend origins | `http://localhost:4200` | No |
| `MAIL_HOST` / `MAIL_PORT` / `MAIL_USERNAME` | Optional | SMTP endpoint/login | `smtp.hostinger.com` / `465` / support mailbox | Username sensitive |
| `MAIL_PASSWORD` | Required for reset email | SMTP password | empty | **Yes** |
| `PASSWORD_RESET_URL_BASE` | Optional | Frontend reset page | local (base) / `https://www.s-implify.tech/auth/change-password` (prod) | No |
| `BUILD_GIT_SHA` | Optional | Shown at `/actuator/info` | `local` | No |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | Optional | Must stay `validate` | `validate` | No |
| `SPRING_JPA_SHOW_SQL` | Optional | SQL logging | `false` | No |
| `MANAGEMENT_HEALTH_MAIL_ENABLED` | Optional | Disable SMTP health probe (dev workflow sets `false`) | — | No |
| `LOGGING_LEVEL_ROOT` / `LOGGING_LEVEL_COM_SIMPLIFY` | Optional | Log levels (compose sets `INFO`) | `INFO` / `DEBUG` (base) | No |
| `MSSQL_SA_PASSWORD` | Local Docker only | SQL Server `sa` password (compose) | `.env` | **Yes** |

### 5.3 Key Application Properties **[V]** (`application.properties`)

| Property | Value | Operational meaning |
|----------|-------|---------------------|
| `server.port` | `8080` | Container/ingress target port |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | `50MB` | Upload ceiling |
| `server.tomcat.connection-timeout` / `keep-alive-timeout` | `220000` ms | Kept under the 240 s Container Apps limit |
| `spring.datasource.hikari.maximum-pool-size` | `10` | Concurrent DB connections per replica |
| `spring.datasource.hikari.connection-timeout` | `20000` ms | Pool wait before failure |
| `spring.jpa.hibernate.ddl-auto` | `validate` | Schema must already match entities or startup fails |
| `spring.jpa.properties.hibernate.jdbc.batch_size` | `500` | Batched inserts |
| `app.jwt.expiration-ms` | `86400000` | 24 h token lifetime |
| `app.password-reset.expiration-ms` | `3600000` | 1 h reset-token lifetime |
| `app.upload.worker.core-pool-size` / `max-pool-size` / `queue-capacity` | `1` / `2` / `10` | Upload concurrency; 503 when full |
| `app.upload.worker.temp-dir` | `${java.io.tmpdir}/simplify-uploads` | Staging directory (ephemeral) |
| `management.endpoints.web.exposure.include` | `health,info` | Only these actuator endpoints are exposed |
| `logging.level.com.simplify` | `DEBUG` (base) / `INFO` (prod profile) | Dev/QA/local run at DEBUG |

### 5.4 Per-Environment Differences **[V]**

| Setting | Local | Dev / QA | Prod |
|---------|-------|----------|------|
| Profile file | none | none | `application-prod.properties` |
| `com.simplify` log level | DEBUG | DEBUG | INFO |
| Hibernate SQL logging | off | off | WARN |
| Liveness/readiness probe groups | off | off | **on** (`readiness` includes `db`) |
| Mail health indicator | on | disabled by workflow | disabled by profile |
| Secrets source | `.env` / base file | GitHub Secrets → Container App | Container App secrets (set in Azure; CI never sees them) |

### 5.5 Secret Management **[V]**

- **Prod:** DB password and JWT secret are Container App secrets referenced via `secretref:` and managed directly in Azure (`deploy-prod.yml` comments).
- **Dev/QA:** GitHub Secrets (`DEV_*`, `QA_*`) are written to Container App secrets by `deploy-azure.yml` on every run.
- **Local:** `.env` file — **currently tracked in git (see §24 P0-1).**

---

## 6. Development Environment Setup

### 6.1 Prerequisites **[V]**

| Tool | Requirement |
|------|-------------|
| JDK | **Temurin 25** |
| Maven | 3.9.x [A] (no Maven wrapper in repo) |
| SQL Server | 2022 (Docker image used) or compatible; TCP 1433 |
| Docker + Compose v2 | For containerised workflow |
| `sqlcmd` | go-sqlcmd or `mssql-tools18` (use `-I`, see §9.2) |

> On the machine used for this analysis, `java` and `mvn` were **not installed**; only Docker 29.2.0 was available. Use the Docker route there.

### 6.2 Option A — Maven + local SQL Server

1. Create the database:
   ```bash
   sqlcmd -S localhost,1433 -U sa -P '<DB_PASSWORD>' -C -Q "CREATE DATABASE simplify_db;"
   ```
2. Apply schema, then seed (see §9.2 for details and the required `-I` flag):
   ```bash
   sqlcmd -S localhost,1433 -U sa -P '<DB_PASSWORD>' -C -I -d simplify_db -i database/complete_schema.sql
   sqlcmd -S localhost,1433 -U sa -P '<DB_PASSWORD>' -C -I -d simplify_db -i database/seed_data.sql
   ```
3. Provide credentials through environment variables (do **not** edit committed files):
   ```bash
   export SPRING_DATASOURCE_PASSWORD='<DB_PASSWORD>'
   export JWT_SECRET='<64+ char random value>'
   ```
4. Run:
   ```bash
   mvn spring-boot:run
   ```
5. Verify: `curl -s http://localhost:8080/actuator/health` → `{"status":"UP"}`.

### 6.3 Option B — Docker (prod-like) **[V]** (`docker-compose.yml`, `DOCKER.md`)

1. `cp .env.example .env`, then set `MSSQL_SA_PASSWORD`, `JWT_SECRET`, `MAIL_PASSWORD` (compose aborts if any is empty).
2. Start: `docker compose up --build -d`
3. Create DB + apply schema/seed (the app will crash-loop on `ddl-auto=validate` until this is done):
   ```bash
   docker exec simplify-sqlserver-prod bash -c \
     '/opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -P "$MSSQL_SA_PASSWORD" -C -Q "IF DB_ID(N'"'"'simplify_db'"'"') IS NULL CREATE DATABASE simplify_db;"'
   docker cp database/complete_schema.sql simplify-sqlserver-prod:/tmp/complete_schema.sql
   docker cp database/seed_data.sql       simplify-sqlserver-prod:/tmp/seed_data.sql
   docker exec simplify-sqlserver-prod bash -c \
     '/opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -P "$MSSQL_SA_PASSWORD" -C -I -d simplify_db -i /tmp/complete_schema.sql'
   docker exec simplify-sqlserver-prod bash -c \
     '/opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -P "$MSSQL_SA_PASSWORD" -C -I -d simplify_db -i /tmp/seed_data.sql'
   docker restart simplify-app-prod
   ```
4. Verify: `curl -s http://localhost:8080/actuator/health`

### 6.4 Option C — Docker (dev, live reload) **[V]** (`docker-compose.dev.yml`)

```bash
docker compose -f docker-compose.dev.yml up --build
```

Mounts the repo at `/app` and runs `mvn spring-boot:run` with DevTools restart. The compose file contains **fallback default credentials** for local convenience — do not reuse them anywhere shared.

### 6.5 IDE **[A]**

IntelliJ IDEA or VS Code with Java 25 SDK; `.idea/` and `.vscode/` are git-ignored. Enable annotation processing (configuration processor is on the classpath).

---

## 7. Build and Packaging

### 7.1 Commands **[V]**

| Purpose | Command |
|---------|---------|
| Compile only | `mvn -B compile` |
| Run tests | `mvn -B test` (currently **no tests exist**) |
| Package fat JAR (as CI) | `mvn package -DskipTests -B --no-transfer-progress` |
| Clean build | `mvn clean package -DskipTests -B` |
| Output | `target/s-implify-server-phase2-1.0.0.jar` |
| Run JAR | `java -jar target/s-implify-server-phase2-1.0.0.jar` |

### 7.2 Container Image **[V]**

`Dockerfile` (multi-stage):

1. **builder** — `eclipse-temurin:25-jdk-jammy` + `apt` Maven; `COPY pom.xml` → `mvn dependency:go-offline` (cached layer) → `COPY src` → `mvn package -DskipTests`.
2. **runtime** — `eclipse-temurin:25-jdk-jammy`, `SPRING_PROFILES_ACTIVE=prod`, installs `curl`, creates non-root `appuser` (uid 1001, shell `/bin/false`), copies `app.jar`, `EXPOSE 8080`.

Local image build and run:

```bash
docker build -t simplify-server:local .
docker run --rm -p 8080:8080 \
  -e SPRING_DATASOURCE_URL='<JDBC_URL>' -e SPRING_DATASOURCE_USERNAME='<DB_USER>' \
  -e SPRING_DATASOURCE_PASSWORD='<DB_PASSWORD>' -e JWT_SECRET='<JWT_SECRET>' \
  -e APP_CORS_ALLOWED_ORIGINS='http://localhost:4200' simplify-server:local
```

### 7.3 Image Tagging **[V]**

| Pipeline | Tags pushed |
|----------|-------------|
| Dev/QA | `<env>-<first 8 chars of SHA>` and moving tag `dev-latest` |
| Prod | full 40-char git SHA (immutable) and moving tag `prod-latest` |

> Note: DevTools is declared `runtime`-scoped; the Spring Boot Maven plugin excludes it from repackaged JARs by default. **[TO BE CONFIRMED]** by inspecting `BOOT-INF/lib` of a built artifact.

---

## 8. Application Startup and Shutdown

### 8.1 Startup Sequence **[V]**

1. JVM starts with container flags (§17).
2. Spring Boot binds configuration; `app.cors.allowed-origins` **must resolve** or startup aborts.
3. HikariCP connects to SQL Server; Hibernate **validates** every mapped entity against the schema (`ddl-auto=validate`). Missing table/column → startup fails.
4. Security chain, upload executor (`upload-worker-*` threads), and Swagger initialise.
5. Tomcat listens on `8080`. Actuator health becomes `UP`.

Expected time: ~30–90 s **[A]** (compose uses a 90 s `start_period`; production CI waits up to 24 × 10 s = 240 s for liveness).

### 8.2 Start Commands

| Context | Command |
|---------|---------|
| Maven | `mvn spring-boot:run` |
| JAR | `java -XX:MaxRAMPercentage=75 -XX:+UseG1GC -jar target/s-implify-server-phase2-1.0.0.jar` |
| Docker compose | `docker compose up -d` |
| Azure (start/restart replica) | `az containerapp revision restart -g rg-simplify -n simplify-server-prod --revision <REVISION_NAME>` |

### 8.3 Shutdown **[V]**

| Context | Command |
|---------|---------|
| Docker compose | `docker compose stop` (keep data) / `docker compose down` (remove containers; volume `sqlserver-data` kept) |
| **Destroy data (DANGEROUS)** | `docker compose down -v` — deletes the SQL Server volume |
| Azure | Scale to zero is only possible if `min-replicas` is 0; deactivate a revision with `az containerapp revision deactivate` |

Graceful behaviour **[V]**: the upload executor sets `waitForTasksToCompleteOnShutdown=true` with `awaitTerminationSeconds=60`. An upload longer than 60 s at shutdown is interrupted and stays `Processing` (see §18 T-8).

### 8.4 Health Verification

| Endpoint | Auth | Environments | Meaning |
|----------|------|--------------|---------|
| `/actuator/health` | none | all | Aggregate health |
| `/actuator/health/liveness` | none | **prod profile only** | Process alive |
| `/actuator/health/readiness` | none | **prod profile only** | Ready **and** DB reachable |
| `/actuator/info` | none | all | Build SHA (`info.build.git-sha`) |
| `/api/health`, `/api/hello` | **JWT** | all | App-level ping |
| `/api/health/db` | **JWT** | all | `SELECT 1` latency; 503 + raw error text on failure |

---

## 9. Database Management

### 9.1 Facts **[V]**

- Engine: SQL Server; schema `dbo`; names are **PascalCase** and mapped exactly (`PhysicalNamingStrategyStandardImpl`).
- **No Flyway/Liquibase.** Schema is applied manually from `database/complete_schema.sql`. The first guard is `IF OBJECT_ID('dbo.States') IS NULL`, so re-running against a partially built DB is a **no-op** and will not repair it.
- `ddl-auto=validate` — the application never changes the schema.
- Many indexes are filtered/computed-column indexes → require `QUOTED_IDENTIFIER ON`.

### 9.2 Script Inventory and Order

| Order | Script | Purpose | Idempotent? |
|-------|--------|---------|-------------|
| 1 | `database/complete_schema.sql` | Create all tables, constraints, indexes | Guarded only by `States` existence |
| 2 | `database/seed_data.sql` | States, roles, academic years, quarters, cut points, sample users/assignments | Yes (`MERGE`) — see warning |
| 3 | `database/optimize_student_mobility_indexes.sql` | Adds `IX_StudentGrowthRecords_Upload_Campus_LocalId` for mobility queries | Yes (guarded) |
| — | `database/drop_all_tables.sql` | Drops all FKs/tables | **DESTRUCTIVE — never run in prod** |

> **Warning (seed data):** `seed_data.sql` inserts a named individual user (`admin@example.com`) with a BCrypt hash plus `SuperAdmin`, `DistrictAdmin`, and `Principal` assignments. **Do not run the seed blindly against production.** Review, replace/rotate that credential, and remove unneeded assignments. **[R]**

> **Note:** A one-off fix for accountability cut points (setting `AcademicYearId = NULL` = "default for all years") was supplied operationally and is reflected in `seed_data.sql`; **no separate script file for it exists in the repository.**

### 9.3 Apply a Script (Azure SQL)

Always pass **`-I`** (enables `QUOTED_IDENTIFIER`); without it index creation fails and leaves a **partial schema**.

```bash
sqlcmd -S <SQL_SERVER>.database.windows.net -U <DB_USER> -P '<DB_PASSWORD>' \
  -d simplify_prod_db -I -b -i database/optimize_student_mobility_indexes.sql
```

`-b` aborts on error. Run from a host whose IP is allowed by the Azure SQL firewall (§24 P1-5).

### 9.4 Schema Change Procedure (current manual process) **[R for improvements]**

1. Author an additive, idempotent `.sql` file in `database/` (guard with `IF NOT EXISTS`).
2. Update `complete_schema.sql` so fresh environments match.
3. Apply to **dev**, deploy app, verify; then **qa**; then **prod**.
4. For prod: take/verify a backup point (§20), apply the script **before** deploying code that requires it (because of `validate`). Additive changes remain backward-compatible with the previous app image, enabling rollback.
5. Record the change (ticket + date + operator) **[TO BE CONFIRMED]** — no change log exists in the repo.

### 9.5 Recovery from a Partial Schema

Symptom: `Schema validation: missing table [...]`.

1. Confirm: `SELECT COUNT(*) FROM sys.tables;` and compare with expected.
2. **Non-production only:** drop and recreate the database, then re-apply with `-I`.
3. **Production:** do **not** drop. Identify the failed statement from the script output and apply only the missing objects manually; escalate to the DBA/owner.

### 9.6 Data Model Highlights **[V]**

- Tenant scoping by `DistrictId` / `CampusCode`.
- Each upload creates a row in an `*Uploads` table with `Status` (`Processing` / `Completed` / `Failed`) and child records keyed by upload ID.
- "Latest upload" pattern: `TOP 1 … ORDER BY GrowthSheetUploadId DESC` per district/year/quarter/campus.
- Accountability cut points: `AcademicYearId NULL` ⇒ default for all years; a year-specific row overrides it.
- Wrong-upload clean-up: see `database/docs/UPLOAD_AND_ROLLBACK.md`; API `DELETE /api/<module>/uploads/{id}` removes an upload (blocked while `Processing`).

---

## 10. API Documentation

### 10.1 Access

| Item | Value |
|------|-------|
| Swagger UI | `/swagger-ui.html` (public) |
| OpenAPI JSON | `/v3/api-docs` (public) |
| Auth scheme | HTTP Bearer JWT (`Authorization: Bearer <token>`) |
| Base path | `/` (context path), all APIs under `/api/` |
| Postman | `postman/` directory exists but is **empty** |

### 10.2 Response Envelope **[V]**

```json
{ "statusCode": 200, "message": "Success", "data": { } }
```

`null` fields are omitted. Errors use the same envelope with `statusCode` = HTTP status.

### 10.3 Global Error Mapping **[V]** (`GlobalExceptionHandler`)

| Exception | HTTP | Note |
|-----------|------|------|
| `HttpMessageNotReadableException` | 400 | Malformed JSON, with hint |
| `IllegalArgumentException` | 400 | Business validation message |
| `MethodArgumentNotValidException` | 400 | Field errors map |
| `IllegalStateException` | **500** | Message is returned to the client |
| Any other exception | Spring default `/error` | No catch-all handler |

### 10.4 Endpoint Catalogue **[V]** (extracted from controller annotations)

**Public (no JWT):** `POST /api/auth/login`, `POST /api/auth/register/super-admin` ⚠, `POST /api/auth/forgot-password`, `POST /api/auth/reset-password`, `/actuator/**`, `/swagger-ui/**`, `/v3/api-docs/**`.
**Everything else requires a valid JWT.**

| Area | Base path | Operations |
|------|-----------|-----------|
| Auth | `/api/auth` | `POST /login`, `POST /switch-role`, `POST /register/super-admin`, `POST /forgot-password`, `POST /reset-password` |
| Health | `/api` | `GET /hello`, `GET /health`, `GET /health/db` |
| Users | `/api/users` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` |
| Roles | `/api/roles` | `GET`, `GET /{id}` |
| States | `/api/states` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| Districts | `/api/districts` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| District academies | `/api/district-academies` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| Campuses | `/api/campuses` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| Campus categories | `/api/campus-categories` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| Campus grades | `/api/campus-grades` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}`, `PUT /sync` |
| Grades | `/api/grades` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| Subjects | `/api/subjects` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` |
| District subjects | `/api/district-subjects` | `GET`, `PUT /sync` |
| Academic years | `/api/academic-years` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| District quarters | `/api/district-quarters` | `GET`, `GET /{id}`, `POST`, `PUT /{id}` |
| Teachers | `/api/teachers` | `GET /by-campus`, `POST /by-scope`, `POST /top` |
| Growth sheet upload | `/api/growth-sheet` | `GET /uploads`, `GET /uploads/{id}`, `POST /upload` (async, **202**), `DELETE /uploads/{id}`, `GET /upload/{uploadId}` (poll) |
| Student growth records | `/api/student-growth-records` | `GET`, `POST /by-teacher` |
| Growth metrics | `/api/growth` | `POST /campus-metrics`, `/campus-category-metrics`, `/overall-metrics`, `/campus-teacher-metrics`, `/campus-teacher-student-metrics`, `/top-classrooms`, `/top-students` |
| Student mobility | `/api/student-mobility` | `POST /quarter-comparison` |
| Dashboard | `/api/dashboard` | `POST /overall-percentages` |
| CCMR | `/api/ccmr` | `GET /uploads`, `/uploads/{id}`, `/records`; `POST /academy-stats`, `/academy-grad-rate-by-month`, `/monthly-rates`, `/upload`; `DELETE /uploads/{id}` |
| Campus attendance | `/api/campus-attendance` | `GET /uploads`, `/uploads/{id}`, `/records`; `POST /monthly-stats`, `/ada-summary`, `/campus-wise-stats`, `/campus-category-ada`, `/lowest-ada-three-days`, `/upload`; `DELETE /uploads/{id}` |
| Individual attendance | `/api/individual-attendance` | `GET /uploads`, `/uploads/{id}`, `/records`; `POST /student-stats`, `/student-stats/by-campus`, `/upload`; `DELETE /uploads/{id}` |
| Student standards | `/api/student-standards` | `GET /uploads`, `/uploads/{id}`; `POST /standard-averages`, `/student-scores`, `/upload`; `DELETE /uploads/{id}` |
| Teacher assessment | `/api/teacher-assessment` | `GET /uploads`, `/uploads/{id}`, `/records`; `POST /upload`; `DELETE /uploads/{id}` |
| Raw scores | `/api/rawscores-uploads` | `POST /upload`, `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` |

### 10.5 Smoke-Test Commands

```bash
BASE=https://<API_HOST>
curl -s -o /dev/null -w "%{http_code}\n" $BASE/actuator/health/liveness     # expect 200 (prod)
curl -s -o /dev/null -w "%{http_code}\n" -X POST $BASE/api/auth/login \
     -H 'Content-Type: application/json' -d '{}'                              # expect 400 or 401
curl -s -H "Authorization: Bearer <TOKEN>" $BASE/api/health/db               # expect status UP
```

---

## 11. Security

### 11.1 Authentication and Authorization **[V]**

| Control | Implementation |
|---------|----------------|
| Authentication | JWT (HS-signed, jjwt 0.12.5), 24 h lifetime, `Authorization: Bearer` |
| Token claims | `sub`=userId, `email`, `role`, `roleId`, `userRoleAssignmentId`, `stateId`, `districtId`, `campusId`, `teacherId` |
| Role switching | `POST /api/auth/switch-role` issues a new JWT for another active assignment |
| Password storage | BCrypt (`BCryptPasswordEncoder`) |
| Password reset | Random token (SecureRandom), **hash stored**, 1 h expiry, generic response (no email enumeration) |
| Session | Stateless; CSRF disabled (acceptable for Bearer-token API) |
| Failed auth response | HTTP 401 JSON from `authenticationEntryPoint` |
| CORS | Explicit origin allow-list from `app.cors.allowed-origins`; `allowCredentials=true`; headers `*` |
| Method-level security | **None** (`@PreAuthorize`/`@EnableMethodSecurity` absent) |
| Role enforcement | Only in `UserService`/`UserController`/`RoleController` (HTTP 403). **Other data endpoints require authentication only.** |

### 11.2 Security Findings (summary — details in §24)

| ID | Finding | Severity |
|----|---------|----------|
| S-1 | `POST /api/auth/register/super-admin` is **publicly accessible** | Critical |
| S-2 | `.env` committed to git history | Critical |
| S-3 | Hard-coded DB credential and fallback JWT secret in committed `application.properties` | Critical |
| S-4 | No server-side district/campus scoping on analytics/upload endpoints | High |
| S-5 | Swagger UI and OpenAPI public in all environments | Medium |
| S-6 | No login throttling/lockout, no token revocation | Medium |
| S-7 | `/api/health/db` and `IllegalStateException` handler return raw exception text | Low–Medium |

### 11.3 Operational Security Procedures

**Rotate the JWT secret (invalidates all sessions):**

1. Generate: `openssl rand -hex 32`.
2. `az containerapp secret set -g rg-simplify -n simplify-server-prod --secrets "jwt-secret=<NEW_SECRET>"`
3. Restart/redeploy so a new revision picks it up: `az containerapp update -g rg-simplify -n simplify-server-prod --revision-suffix rotate$(date +%m%d%H%M)`
4. Notify users they must log in again.

**Rotate the DB password:** change the Azure SQL login password → `az containerapp secret set … --secrets "db-password=<NEW>"` → new revision → verify `/actuator/health/readiness`. Also update any other consumers **[TO BE CONFIRMED]**.

**Rotate SMTP password:** update `MAIL_PASSWORD` env/secret on the Container App; verify with a forgot-password test.

**Dependency/vulnerability scanning:** Prod pipeline runs Trivy on the image (**informational only**, `--exit-code 0`). No SCA (Dependabot/OWASP) is configured in the repo **[V]**. **[R]** Add Dependabot and make HIGH/CRITICAL image findings blocking.

---

## 12. Azure DevOps CI/CD (and what is actually used)

> **[V] No Azure DevOps pipeline exists in this repository** (no `azure-pipelines.yml`, no `.azuredevops/`). CI/CD is implemented with **GitHub Actions**. The requirement to document Azure DevOps is therefore addressed by documenting the real pipelines and mapping them to Azure DevOps concepts. Any Azure DevOps project that may exist outside the repository is **[TO BE CONFIRMED]**.

### 12.1 Pipeline Inventory

| Workflow | File | Trigger | Target |
|----------|------|---------|--------|
| Deploy to Azure Container Apps (Dev/QA) | `.github/workflows/deploy-azure.yml` | push to `dev`; manual `workflow_dispatch` (choose `dev`/`qa`) | `simplify-server-dev` |
| Deploy Backend to Production | `.github/workflows/deploy-prod.yml` | push to `prod`; manual `workflow_dispatch` (optional `image_tag`) | `simplify-server-prod` |

### 12.2 Branching and Promotion **[V]**

```mermaid
flowchart LR
    F["feature / Phase-N branches"] -->|"PR + merge"| D["dev"]
    D -->|"auto deploy"| DEV["simplify-server-dev"]
    D -->|"promotion merge [A]"| P["prod"]
    P -->|"auto deploy"| PROD["simplify-server-prod"]
```

`main` is the repository default branch (`origin/HEAD`). The promotion path `dev → prod` and `main`'s role are **[TO BE CONFIRMED]**; branch protection rules are **[TO BE CONFIRMED]**.

### 12.3 Dev/QA Pipeline Stages **[V]**

| # | Stage | Detail |
|---|-------|--------|
| 1 | Determine env | From dispatch input or branch → `ENV_NAME`, tag `<env>-<sha8>` |
| 2 | Select secrets | `DEV_*` or `QA_*` GitHub Secrets |
| 3 | Build | Temurin 25, Maven cache, `mvn package -DskipTests` (**tests skipped**) |
| 4 | Registry login | `azure/docker-login` with **ACR admin username/password** secrets |
| 5 | Image | `docker build` and push SHA tag + `dev-latest` |
| 6 | Azure login | `azure/login` with long-lived `AZURE_CREDENTIALS` (service principal JSON) |
| 7 | Secrets | `az containerapp secret set` (`db-password`, `jwt-secret`) |
| 8 | Deploy | `az containerapp update` with env vars (profile `dev`, DB URL/user, CORS, `ddl-auto=validate`, mail health off) |
| 9 | Verify | `sleep 90`, `curl /actuator/health` with `\|\| true` (**cannot fail the job**) |

> **Defect [V]:** Steps 7–8 hard-code `simplify-server-dev` and `SPRING_PROFILES_ACTIVE=dev` regardless of the selected environment. Selecting `qa` deploys **QA database credentials and QA JWT secret onto the dev app** (and `simplify-server-qa` is never updated). See §24 P1-1.

### 12.4 Production Pipeline Stages **[V]**

| # | Stage | Detail |
|---|-------|--------|
| 1 | Environment gate | Job uses GitHub **`environment: production`** (approval rules **[TO BE CONFIRMED]**) |
| 2 | Resolve tag | `inputs.image_tag` ⇒ redeploy existing image (no rebuild); else build HEAD |
| 3 | Test | `mvn test` (no tests exist ⇒ passes vacuously) |
| 4 | Build JAR | `mvn package -DskipTests` |
| 5 | Azure login | **OIDC / workload identity** (`vars.AZURE_CLIENT_ID/TENANT_ID/SUBSCRIPTION_ID`); no stored client secret |
| 6 | ACR login | `az acr login` (Azure AD) |
| 7 | Image | build; tags = full SHA + `prod-latest` |
| 8 | Sanity | `docker run … whoami && test -f /app/app.jar` |
| 9 | Scan | Trivy HIGH/CRITICAL, **informational** (`continue-on-error`, exit 0) |
| 10 | Push | SHA + `prod-latest` |
| 11 | Existence check | (redeploy path) `az acr repository show` |
| 12 | Deploy | `az containerapp update --image …:<SHA>` (does **not** touch secrets/env) |
| 13 | Wait healthy | Poll `/actuator/health/liveness` up to 24 × 10 s |
| 14 | Readiness | `/actuator/health/readiness` must be 200 (includes DB) |
| 15 | Smoke | `POST /api/auth/login` with `{}` must return 400/401 |
| 16 | Summary | Writes SHA/image/URL to job summary |

Controls: `concurrency: production-backend` (`cancel-in-progress: false`), job `timeout-minutes: 20`, `permissions: contents: read, id-token: write`.

### 12.5 Required Pipeline Configuration **[TO BE CONFIRMED]**

| Where | Item |
|-------|------|
| GitHub Secrets | `ACR_USERNAME`, `ACR_PASSWORD`, `AZURE_CREDENTIALS`, `DEV_DB_URL/USERNAME/PASSWORD`, `DEV_JWT_SECRET`, `QA_DB_URL/USERNAME/PASSWORD`, `QA_JWT_SECRET` |
| GitHub Variables | `AZURE_CLIENT_ID`, `AZURE_TENANT_ID`, `AZURE_SUBSCRIPTION_ID` |
| GitHub Environment | `production` (required reviewers, branch restriction) |
| Azure | Federated credential on the app registration for the repo/`prod` branch/`production` environment; RBAC on `rg-simplify` and ACR |

### 12.6 Azure DevOps Equivalents (if migration is ever required) **[R]**

| GitHub Actions | Azure DevOps |
|----------------|--------------|
| Workflow | YAML pipeline |
| `environment: production` | Environment with approvals/checks |
| Repo secrets / vars | Variable groups / Key Vault-linked group |
| OIDC `azure/login` | Service connection (workload identity federation) |
| `concurrency` | Exclusive lock check |

No such pipeline was created.

---

## 13. Deployment and Hosting

### 13.1 Hosting Model **[V]**

Docker image → Azure Container Registry → **Azure Container Apps** (external HTTP ingress, target port 8080) → **Azure SQL Database**. No Kubernetes, Helm, Terraform, or Bicep assets exist. No IIS/Tomcat WAR/Linux-service deployment is used; the app is a self-contained executable JAR running in a container.

### 13.2 Platform Constraints **[V]**

- Request ceiling **240 s** at ingress (Tomcat timeouts deliberately 220 s). Long synchronous endpoints must finish within this window.
- Large uploads are asynchronous to stay within the ceiling.
- Container filesystem is **ephemeral** — staged upload files are lost on restart.

### 13.3 Initial Provisioning (one-time) **[V]**

`azure-setup.sh` (already executed historically **[TO BE CONFIRMED]**) creates SQL server, 3 databases, 3 Container Apps, and a contributor service principal. **Operational cautions:**

- It prints every generated secret (SQL password, JWT secrets, ACR credentials, SP JSON) to the terminal — run only in a private session and never capture the output to shared logs.
- It reuses a **single SQL admin password** for all three databases and wires the **admin login** into every app.
- It contains a hard-coded subscription ID (not reproduced here).
- It sets `min-replicas 0`, `max-replicas 1`, 0.5 vCPU / 1 GiB for **all** apps including production.

### 13.4 Configuring a Container App (reference)

```bash
az containerapp show -g rg-simplify -n simplify-server-prod \
  --query "{image:properties.template.containers[0].image, replicas:properties.template.scale, res:properties.template.containers[0].resources, mode:properties.configuration.activeRevisionsMode}"
```

Use this to resolve the **[TO BE CONFIRMED]** items in §3.4 and §15.

---

## 14. Production Deployment Procedure

### 14.1 Release Flow

```mermaid
flowchart TD
    A["Change merged to dev and verified"] --> B["Release approved [TBC]"]
    B --> C{"DB change required?"}
    C -- yes --> D["Backup point verified (§20)<br/>Apply additive SQL to prod DB with -I"]
    C -- no --> E
    D --> E["Merge/promote to prod branch"]
    E --> F["deploy-prod.yml starts<br/>production environment approval"]
    F --> G["Build, test, image, scan, push"]
    G --> H["az containerapp update (new revision)"]
    H --> I{"liveness 200<br/>within 240 s?"}
    I -- no --> R["Rollback (§15)"]
    I -- yes --> J{"readiness 200<br/>(DB ok)?"}
    J -- no --> R
    J -- yes --> K{"login smoke<br/>400/401?"}
    K -- no --> R
    K -- yes --> L["Post-deploy verification (14.4)"]
```

### 14.2 Pre-Deployment Checklist

1. [ ] Change ticket approved; release notes prepared. **[TO BE CONFIRMED]** process.
2. [ ] Code merged to `dev`, deployed, and manually verified on dev.
3. [ ] DB scripts (if any) reviewed, additive, idempotent, tested on dev.
4. [ ] Azure SQL recovery point available (§20); note the UTC timestamp.
5. [ ] No upload is `Processing` in prod (restart would orphan it):
   ```sql
   SELECT 'GrowthSheet' AS Module, GrowthSheetUploadId AS Id, UploadedAt FROM dbo.GrowthSheetUploads WHERE Status = 'Processing';
   ```
   *(Other upload tables follow the same `Status` column pattern [A].)*
6. [ ] Required env/secrets exist on the prod Container App (`JWT_SECRET`, DB password, CORS, mail).
7. [ ] Change window communicated to users.

### 14.3 Deployment Steps

1. **(If DB change)** apply script to prod DB (§9.3) and verify:
   ```bash
   sqlcmd -S <SQL_SERVER>.database.windows.net -U <DB_USER> -P '<DB_PASSWORD>' -d simplify_prod_db -I -b -i database/<script>.sql
   ```
2. Promote code: merge the release commit into `prod` (**[TO BE CONFIRMED]** exact merge/PR policy) **or** run the workflow manually: GitHub → Actions → *Deploy Backend to Production* → *Run workflow* on `prod`.
3. Approve the `production` environment gate if configured.
4. Watch the run; it must pass: liveness → readiness → login smoke. Record the deployed **git SHA** from the job summary.
5. If any gate fails the job fails and Container Apps keeps the previous healthy revision serving traffic **[V per workflow comment]** — proceed to §15.

### 14.4 Post-Deployment Verification

```bash
BASE=https://<API_HOST>
curl -s $BASE/actuator/health/readiness
curl -s $BASE/actuator/info                         # confirm build.git-sha equals the released SHA *
az containerapp logs show -g rg-simplify -n simplify-server-prod --tail 100
```

\* `info.build.git-sha` reflects the `BUILD_GIT_SHA` env var. **The prod pipeline does not set it** [V], so it will show `local` unless configured. Use the image tag from `az containerapp show` as the authoritative version.

Functional checks: log in with a test account; open one growth metrics screen; confirm a read endpoint such as `POST /api/student-mobility/quarter-comparison` responds within the expected time; confirm no new ERROR lines in logs.

### 14.5 Sign-off

Deployment owner records: SHA, time (UTC), approver, DB scripts applied, verification result **[TO BE CONFIRMED]** location (ticket/wiki).

---

## 15. Rollback and Recovery

### 15.1 Decision Guide

```mermaid
flowchart TD
    S["Deployment problem"] --> Q1{"Pipeline failed before<br/>traffic shift?"}
    Q1 -- yes --> N1["Old revision still serving.<br/>Fix forward; no action on prod."]
    Q1 -- no --> Q2{"DB schema change<br/>included?"}
    Q2 -- no --> A["Application rollback<br/>(15.2)"]
    Q2 -- "yes, additive" --> A
    Q2 -- "yes, destructive/data" --> D["Application rollback AND<br/>DB restore decision (15.4)"]
```

### 15.2 Application Rollback — Preferred: Redeploy a Known-Good Image **[V]**

Production images are tagged with the full git SHA and **never overwritten** (only `prod-latest` moves).

1. Identify the last good SHA: previous successful *Deploy Backend to Production* run summary, or list tags:
   ```bash
   az acr repository show-tags --name simplifyacrshahid2026 --repository simplify-server \
     --orderby time_desc --top 10 -o tsv
   ```
2. GitHub → Actions → *Deploy Backend to Production* → *Run workflow* → set **`image_tag`** = that SHA. The pipeline skips build/test, verifies the image exists in ACR, deploys it, and re-runs liveness/readiness/smoke gates.

### 15.3 Application Rollback — Emergency CLI (if GitHub is unavailable)

```bash
az containerapp update -g rg-simplify -n simplify-server-prod \
  --image simplifyacrshahid2026.azurecr.io/simplify-server:<GOOD_SHA>
```

Alternative if the app runs in **multiple-revision mode** **[TO BE CONFIRMED]**:

```bash
az containerapp revision list -g rg-simplify -n simplify-server-prod -o table
az containerapp ingress traffic set -g rg-simplify -n simplify-server-prod --revision-weight <GOOD_REVISION>=100
```

> Never roll back by re-running an older workflow on the `prod` branch tip — that rebuilds HEAD. Use `image_tag`.

> Configuration/secret changes are **not** versioned by image rollback. If the incident was caused by an env/secret change, revert that explicitly.

### 15.4 Database Recovery

- Because `validate` mode requires the schema to match entities, rolling the app **back** to an image that predates an **additive** schema change is safe (extra columns/indexes are ignored). Rolling back across a **breaking** change is not.
- Data-only mistakes (e.g., a wrong upload): use the API `DELETE /api/<module>/uploads/{id}` or follow `database/docs/UPLOAD_AND_ROLLBACK.md`.
- Corruption/destructive error: Azure SQL point-in-time restore to a **new** database (§20.3), validate, then repoint the app (`SPRING_DATASOURCE_URL`) or copy data back. **Never overwrite production in place without sign-off.**

### 15.5 Post-Rollback

1. Confirm readiness/liveness 200 and login works.
2. Confirm `az containerapp show … image` equals the intended SHA.
3. Open an incident/post-mortem record (§19).
4. Disable auto-promotion until fixed **[R]**.

---

## 16. Logging and Monitoring

### 16.1 Logging **[V]**

| Aspect | Status |
|--------|--------|
| Framework | Spring Boot default Logback via SLF4J (no custom `logback*.xml`) |
| Format | Default plain-text console pattern (**not structured/JSON**) |
| Destination | stdout/stderr → Container Apps → **Log Analytics (`simplify-logs`)** |
| File logging | None (`*.log`, `logs/` git-ignored) |
| Levels | root `INFO`; `com.simplify` `DEBUG` (base) / `INFO` (prod profile); Hibernate SQL `WARN` in prod |
| Correlation IDs / MDC | None |
| Sensitive logging risk | DEBUG on dev/QA/local may log business data; `GlobalExceptionHandler` logs invalid JSON bodies' cause at DEBUG |

Change log level at runtime **without code change** (new revision):

```bash
az containerapp update -g rg-simplify -n simplify-server-prod \
  --set-env-vars LOGGING_LEVEL_COM_SIMPLIFY=DEBUG
# revert afterwards:
az containerapp update -g rg-simplify -n simplify-server-prod \
  --set-env-vars LOGGING_LEVEL_COM_SIMPLIFY=INFO
```

### 16.2 Viewing Logs

| Source | Command |
|--------|---------|
| Azure live stream | `az containerapp logs show -g rg-simplify -n simplify-server-prod --follow --tail 200` |
| Azure system logs | `az containerapp logs show -g rg-simplify -n simplify-server-prod --type system` |
| Docker (local) | `docker logs -f simplify-app-prod` |
| Log Analytics (KQL) | see below |

```kusto
ContainerAppConsoleLogs_CL
| where ContainerAppName_s == "simplify-server-prod"
| where Log_s has_any ("ERROR", "Exception", "OutOfMemory")
| order by TimeGenerated desc
| take 200
```

*(Table/column names depend on the workspace schema — **[TO BE CONFIRMED]**.)*

### 16.3 Monitoring **[V]/[TO BE CONFIRMED]**

| Capability | Status |
|------------|--------|
| Health endpoints | Present (§8.4) |
| Metrics endpoint (`/actuator/metrics`, Prometheus) | **Not exposed** (`exposure.include=health,info`) |
| Application Insights / APM | **Not configured in repo** |
| Azure Monitor alerts (5xx, restarts, CPU/memory, SQL DTU/vCore, availability) | [TO BE CONFIRMED] — none defined in repo |
| Uptime probe | Container Apps probes **[TO BE CONFIRMED]**; CI performs one-time checks only |

**[R] Minimum alert set:** replica restart count > 0; HTTP 5xx rate; liveness/readiness failures; memory working set > 85 %; Azure SQL CPU/log-IO/connection failures; availability test on `/actuator/health/readiness`; `ExitOnOutOfMemoryError` events (container restarts).

### 16.4 Audit Trail

No application audit log exists beyond `CreatedBy/UpdatedBy` columns and upload tables **[V]**. Authentication events (success/failure) are **not** logged by the application (JWT parse failures only at DEBUG).

---

## 17. JVM and Performance Management

### 17.1 JVM Flags **[V]** (`Dockerfile`)

| Flag | Effect |
|------|--------|
| `-XX:+UseContainerSupport` | Honour cgroup limits |
| `-XX:MaxRAMPercentage=75.0` | Heap ≤ 75 % of container memory |
| `-XX:InitialRAMPercentage=50.0` | Initial heap 50 % |
| `-XX:+UseG1GC` | G1 collector |
| `-XX:+ExitOnOutOfMemoryError` | Crash on OOM so the platform restarts the replica |
| `-Djava.security.egd=file:/dev/./urandom` | Faster startup entropy |

At the script default of **1 GiB**, max heap ≈ **768 MiB**; remaining ~256 MiB must cover metaspace, thread stacks, and direct buffers. **[A]** This is tight for parsing 50 MB `.xlsx` files with Apache POI (see §18 T-6). **[TO BE CONFIRMED]** actual prod memory.

### 17.2 Capacity Parameters **[V]**

| Parameter | Value | Implication |
|-----------|-------|-------------|
| Hikari pool | 10 per replica | Upload worker (≤2 threads) + request threads share this; long uploads can starve reads |
| Upload workers | 1–2, queue 10 | 13 concurrent uploads max in flight/queued; 14th → HTTP 503 |
| Tomcat threads | Spring default (200) [A] | Not tuned |
| Hibernate batch | 500 | Batch insert size |
| Azure SQL | Serverless 0.5–1 vCore, auto-pause 60 min | First query after pause can take tens of seconds; capacity is small for heavy analytics |

### 17.3 Known Performance Hot Spots **[V from this engagement]**

- `POST /api/student-mobility/quarter-comparison` was previously very slow (> 10 min). The repository query now uses CTEs over the latest upload and `EXCEPT/INTERSECT` with `COUNT_BIG`, supported by index `IX_StudentGrowthRecords_Upload_Campus_LocalId`. **Ensure `optimize_student_mobility_indexes.sql` is applied in every environment**; without it the endpoint regresses.
- Growth endpoints scan `StudentGrowthRecords` for the latest upload; keep statistics current (§21).

### 17.4 Diagnostics **[A]** (image contains a full JDK)

```bash
az containerapp exec -g rg-simplify -n simplify-server-prod --command /bin/sh
# inside the container:
jcmd 1 VM.flags
jcmd 1 GC.heap_info
jcmd 1 Thread.print | head -100
```

Heap dumps are **not** retained (ephemeral disk, no dump flags). **[R]** Add `-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=<mounted volume>` only with a mounted volume and a data-handling approval (dumps contain student data).

### 17.5 Tuning Guidance

| Symptom | Action |
|---------|--------|
| OOM kills during upload | Increase memory to ≥ 2 GiB (`az containerapp update --cpu 1 --memory 2Gi`), keep `app.upload.worker.max-pool-size` ≤ 2 |
| Pool exhaustion (`HikariPool … Connection is not available`) | Investigate slow queries first; only then raise `spring.datasource.hikari.maximum-pool-size` (check Azure SQL connection limits) |
| Cold-start latency | Set `--min-replicas 1` for production **[R]** |
| Slow analytics | Confirm indexes, update statistics, review query plans in Azure SQL Query Store |

---

## 18. Troubleshooting

| # | Symptom | Likely cause | Verification | Resolution |
|---|---------|--------------|--------------|-----------|
| T-1 | App exits at startup: `Could not resolve placeholder 'app.cors.allowed-origins'` | Property missing/commented in an older build | Check logs; `application.properties` | Ensure `app.cors.allowed-origins=${APP_CORS_ALLOWED_ORIGINS:http://localhost:4200}` is present; set `APP_CORS_ALLOWED_ORIGINS` |
| T-2 | `Cannot open database "simplify_db" requested by the login` | DB not created | `sqlcmd … -Q "SELECT name FROM sys.databases"` | `CREATE DATABASE simplify_db;` then apply schema/seed |
| T-3 | `Schema validation: missing table [X]` | Schema not applied or **partially** applied (script run without `-I`) | `SELECT COUNT(*) FROM sys.tables` | §9.5: recreate (non-prod) or patch missing objects (prod) |
| T-4 | `CREATE INDEX failed … QUOTED_IDENTIFIER` / `UPDATE failed … computed column` | Missing `-I` in `sqlcmd` (or `SET QUOTED_IDENTIFIER ON`) | Error text | Re-run with `sqlcmd -I` |
| T-5 | `Failed to obtain JDBC Connection` / login failed | Wrong URL/credentials; SQL server down; Azure SQL firewall; **serverless DB auto-paused** | `GET /api/health/db`; Azure portal; retry after 30–60 s | Fix env/secret; allow IP/Azure services; wait for resume |
| T-6 | Replica restarts during upload; log has `OutOfMemoryError` | Heap too small for large `.xlsx` | Log Analytics; restart count | Raise memory (§17.5); re-upload |
| T-7 | `HTTP 503 … busy` on upload | Upload queue (10) full | Response body; `Processing` rows | Wait for queue to drain; avoid parallel bulk uploads; raise `queue-capacity` only with capacity review |
| T-8 | Upload stuck in `Processing`; `DELETE` refused ("Cannot delete … while status is Processing") | Replica restarted/crashed mid-job; **no startup recovery exists** | `SELECT … WHERE Status='Processing'` older than expected | Confirm no worker is active (check logs). Then, with DBA approval: `UPDATE dbo.GrowthSheetUploads SET Status='Failed', ErrorMessage='Interrupted by restart' WHERE GrowthSheetUploadId=<ID> AND Status='Processing';` then delete via API and re-upload |
| T-9 | CORS error in browser; API works via curl | Origin not in `APP_CORS_ALLOWED_ORIGINS` | Browser console; env var | Add exact origin (scheme+host, no trailing slash); new revision |
| T-10 | All users get 401 after deploy | `JWT_SECRET` changed/lost; clock skew; wrong env secret | Compare secret ref; decode token `exp` | Restore correct secret (users re-login); verify `secretref:jwt-secret` |
| T-11 | `401` JSON "Missing or invalid JWT" | Expired (24 h) or malformed token | Decode JWT | Re-login / `switch-role` |
| T-12 | `403 Not authorized to list users…` | Role/scope rule in `UserService` | Active role in token | Switch to proper role or adjust assignment |
| T-13 | `csGrade` / `growthGrade` null in metrics | No applicable cut points (year-specific missing and NULL-year default missing) or no `campusCode`/category | `SELECT * FROM dbo.AccountabilityCutPoints` (name per schema) | Seed default cut points with `AcademicYearId = NULL` (see `seed_data.sql`) |
| T-14 | Teacher names blank after growth upload | Fixed in code (upsert) — older image | Compare deployed SHA with commit `ae586cc` | Deploy fixed version; re-upload or backfill |
| T-15 | Academic year/quarter missing in UI | Not seeded (e.g., `2026-2027`) | `SELECT * FROM dbo.AcademicYears; SELECT * FROM dbo.DistrictQuarters;` | Run seed (reviewed) or insert via API |
| T-16 | Password-reset email not delivered | Wrong/empty `MAIL_PASSWORD`; SMTP blocked | Log lines from `PasswordResetNotificationService`; test SMTP 465 reachability | Fix secret; ensure egress to `smtp.hostinger.com:465` |
| T-17 | Dev pipeline "succeeds" but app unhealthy | Final health step is non-blocking (`\|\| true`) | `az containerapp logs show -n simplify-server-dev` | Inspect logs; consider hardening (§24) |
| T-18 | QA deploy changed the **dev** app | Pipeline defect (§12.3) | Compare `SPRING_DATASOURCE_URL` of dev app | Re-run dev deploy; fix pipeline |
| T-19 | Prod deploy fails "did not respond healthy in time" | Startup > 240 s, DB unreachable (readiness includes DB), bad env | Container logs of new revision | Fix cause; rollback (§15) |
| T-20 | `docker compose up` aborts: "Set X in .env" | Required variable empty | Compose error | Populate `.env` (keys in `.env.example`) |
| T-21 | Compose app restarts forever | DB empty (validate fails) or DB not healthy | `docker logs simplify-app-prod` | §6.3 step 3 |
| T-22 | Swagger shows but "Authorize" fails | Using expired token | — | Obtain new token via `/api/auth/login` |
| T-23 | `HikariPool-1 - Connection is not available, request timed out after 20000ms` | Pool exhausted / long-running queries / uploads | Thread dump; Query Store | §17.5 |
| T-24 | Request killed at ~240 s (504) | Platform ingress limit | Duration in logs | Optimise query or make async; do not raise Tomcat timeouts above 240 s |

---

## 19. Incident Management

### 19.1 Severity Matrix **[R]** (targets are proposals — **[TO BE CONFIRMED]** by management)

| Sev | Definition | Examples | Response target | Update cadence |
|-----|-----------|----------|-----------------|----------------|
| **Sev-1** | Production down or data exposure/corruption | Liveness failing; DB unreachable; suspected credential compromise; unauthorised SuperAdmin created | 15 min | 30 min |
| **Sev-2** | Major feature degraded | Uploads failing; key analytics endpoint > 240 s; login failures for a district | 1 h | 2 h |
| **Sev-3** | Minor/degraded with workaround | One report slow; email delays | 1 business day | Daily |
| **Sev-4** | Cosmetic / request | Doc or minor UI-linked API issue | Backlog | — |

### 19.2 Response Workflow

```mermaid
flowchart LR
    D["Detect<br/>(alert / user report)"] --> T["Triage<br/>assign severity + commander"]
    T --> C["Contain<br/>(rollback, disable, rotate)"]
    C --> I["Investigate<br/>logs, health, DB"]
    I --> R["Resolve and verify"]
    R --> P["Post-incident review<br/>within 5 working days"]
```

### 19.3 First-Response Checklist (production)

1. Check `GET /actuator/health/liveness` and `/readiness`.
2. `az containerapp show … --query properties.runningStatus` and `az containerapp revision list …` (recent revision?).
3. `az containerapp logs show … --tail 200` — look for startup errors, OOM, Hikari, SQL errors.
4. Check Azure SQL: paused? failed logins? CPU/IO saturated? Firewall changes?
5. Recent change? (deploy SHA, env/secret change, DB script.) If yes and plausible → **roll back first, diagnose second** (§15).
6. Communicate status per matrix; log timeline.

### 19.4 Security Incident Specifics

- **Suspected credential/JWT leak:** rotate JWT secret (§11.3) and DB password immediately; review Azure SQL audit/sign-in logs **[TO BE CONFIRMED]**.
- **Unauthorised SuperAdmin:** list assignments and disable:
  ```sql
  SELECT u.UserId, u.Email, u.CreatedAt FROM dbo.Users u
  JOIN dbo.UserRoleAssignments a ON a.UserId = u.UserId
  JOIN dbo.Roles r ON r.RoleId = a.RoleId WHERE r.RoleName = N'SuperAdmin';
  UPDATE dbo.Users SET IsActive = 0 WHERE UserId = <ID>;   -- after confirmation
  ```
  *(Column names per entity mapping; verify against `complete_schema.sql` before executing [A].)*
- **Data exposure:** engage the data-protection/privacy contact **[TO BE CONFIRMED]** — the system holds student-level education records.

### 19.5 Escalation Contacts

[TO BE CONFIRMED] — no on-call roster, contact list, or paging tool is defined in the repository.

---

## 20. Backup and Disaster Recovery

### 20.1 Current State

| Item | Status |
|------|--------|
| Azure SQL automated backups (PITR + LTR) | Azure-managed for Azure SQL Database; **retention period and LTR policy [TO BE CONFIRMED]** (platform default PITR is typically 7 days **[A]**) |
| Backup storage redundancy | **Local (LRS)** for databases created by `azure-setup.sh` — i.e., no zone/geo copy **[V in script]**; prod current value **[TO BE CONFIRMED]** |
| Geo-replication / failover group | None in repo — **[TO BE CONFIRMED]** |
| Local Docker DB | Named volume `sqlserver-data`; **no backup job** |
| Application state | Stateless (JWT); uploads staged on ephemeral disk (not backed up, not needed after completion) |
| Source/config backup | Git (GitHub); infrastructure is **not** code-defined, so Azure config is not reproducible from the repo |
| RPO / RTO | **Not defined** — **[TO BE CONFIRMED]**; proposal: RPO ≤ 15 min (PITR granularity), RTO ≤ 4 h **[R]** |

### 20.2 Manual Backup (export) **[R]**

Before risky DB changes, in addition to PITR:

```bash
az sql db export -g rg-simplify -s <SQL_SERVER_NAME> -n simplify_prod_db \
  -u <DB_USER> -p '<DB_PASSWORD>' \
  --storage-key-type StorageAccessKey --storage-key '<KEY>' \
  --storage-uri 'https://<ACCOUNT>.blob.core.windows.net/<CONTAINER>/simplify_prod_db_<YYYYMMDD>.bacpac'
```

Local Docker DB backup:

```bash
docker exec simplify-sqlserver-prod bash -c \
 '/opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -P "$MSSQL_SA_PASSWORD" -C -Q "BACKUP DATABASE simplify_db TO DISK=N'"'"'/var/opt/mssql/data/simplify_db.bak'"'"' WITH INIT, COMPRESSION"'
docker cp simplify-sqlserver-prod:/var/opt/mssql/data/simplify_db.bak ./simplify_db.bak
```

### 20.3 Restore Procedures

**Point-in-time restore (Azure SQL) to a new database:**

```bash
az sql db restore -g rg-simplify -s <SQL_SERVER_NAME> -n simplify_prod_db \
  --dest-name simplify_prod_db_restore --time "<UTC_TIMESTAMP>"
```

1. Validate row counts/key tables in the restored DB.
2. Either (a) repoint `SPRING_DATASOURCE_URL` to the restored DB via a new revision, or (b) copy specific data back; (c) rename databases under change control.
3. Re-run §14.4 verification. Reset firewall/permissions as needed.

**Deleted-database restore:** `az sql db restore --deleted-time …` (requires the deleted DB to be within retention).

### 20.4 Disaster Scenarios

| Scenario | Recovery approach |
|----------|-------------------|
| Bad deployment | Rollback image (§15) — minutes |
| Bad data upload | Delete upload via API / UPLOAD_AND_ROLLBACK guide |
| DB corruption/accidental delete | PITR to new DB (§20.3) |
| Region outage (`westus2`) | **No documented DR.** Rebuild SQL + Container App in another region from backups; requires geo-redundant backups, which are **not** configured for LRS. **[TO BE CONFIRMED]** |
| Container registry loss | Rebuild images from git (`prod` branch SHA) via workflow |
| Secret loss | Regenerate (§11.3); all users re-authenticate |

### 20.5 DR Test Cadence **[R]**

Quarterly restore drill to a scratch DB, recording elapsed time against the RTO.

---

## 21. Routine Maintenance

| Frequency | Task | Owner | Notes |
|-----------|------|-------|-------|
| Daily | Review error rate/restarts/health; check no stuck `Processing` uploads | Ops | See T-8 query |
| Weekly | Review Azure SQL performance (Query Store), failed logins | DBA/Ops | |
| Weekly | Review Trivy output and dependency advisories | Dev lead | Scan is non-blocking today |
| Monthly | Update statistics / index maintenance on large tables (`StudentGrowthRecords`, `Students`, CCMR/attendance) | DBA | Recommended in `database/docs/PRODUCTION_READINESS.md` |
| Monthly | Review GitHub/Azure access (SP, OIDC, ACR credentials) | Security | |
| Quarterly | Rotate JWT secret, DB, SMTP, ACR credentials | Security/Ops | §11.3 |
| Quarterly | Restore drill (§20.5); review RPO/RTO | Ops | |
| Per academic year (July–Aug) | Seed new `AcademicYears` and `DistrictQuarters`; confirm cut points (default `AcademicYearId = NULL`) | Data admin | Pattern in `seed_data.sql` (2025-2026, 2026-2027) |
| Per release | Apply DB scripts in order dev → qa → prod; run smoke tests | Release owner | §14 |
| As needed | Upgrade Java/Spring Boot/POI/jjwt | Dev lead | Java 25 is a **non-LTS** release **[A]** — plan a move to the next LTS |
| As needed | Prune ACR images (keep last N SHAs; **keep known-good rollback targets**) | Ops | |

Index/statistics maintenance (reference):

```sql
UPDATE STATISTICS dbo.StudentGrowthRecords WITH FULLSCAN;
-- Index fragmentation check
SELECT OBJECT_NAME(ips.object_id) AS TableName, i.name AS IndexName, ips.avg_fragmentation_in_percent
FROM sys.dm_db_index_physical_stats(DB_ID(), NULL, NULL, NULL, 'LIMITED') ips
JOIN sys.indexes i ON i.object_id = ips.object_id AND i.index_id = ips.index_id
WHERE ips.avg_fragmentation_in_percent > 30 AND ips.page_count > 1000;
```

---

## 22. Operational Command Reference

### 22.1 Azure Container Apps

```bash
az login
az account set --subscription <SUBSCRIPTION_ID>

# Status / config
az containerapp show -g rg-simplify -n simplify-server-prod -o jsonc
az containerapp show -g rg-simplify -n simplify-server-prod --query properties.configuration.ingress.fqdn -o tsv
az containerapp revision list -g rg-simplify -n simplify-server-prod -o table

# Logs
az containerapp logs show -g rg-simplify -n simplify-server-prod --follow --tail 200
az containerapp logs show -g rg-simplify -n simplify-server-prod --type system

# Scale / resources
az containerapp update -g rg-simplify -n simplify-server-prod --min-replicas 1 --max-replicas 2
az containerapp update -g rg-simplify -n simplify-server-prod --cpu 1 --memory 2Gi

# Env / secrets (never echo values)
az containerapp secret list -g rg-simplify -n simplify-server-prod -o table        # names only
az containerapp secret set  -g rg-simplify -n simplify-server-prod --secrets "jwt-secret=<VALUE>"
az containerapp update      -g rg-simplify -n simplify-server-prod --set-env-vars APP_CORS_ALLOWED_ORIGINS=<ORIGINS>

# Restart a revision
az containerapp revision restart -g rg-simplify -n simplify-server-prod --revision <REVISION>

# Shell into replica
az containerapp exec -g rg-simplify -n simplify-server-prod --command /bin/sh
```

### 22.2 Azure Container Registry

```bash
az acr repository list --name simplifyacrshahid2026 -o tsv
az acr repository show-tags --name simplifyacrshahid2026 --repository simplify-server --orderby time_desc --top 20 -o tsv
az acr repository show --name simplifyacrshahid2026 --image simplify-server:<TAG>
```

### 22.3 Azure SQL

```bash
az sql server list -g rg-simplify -o table
az sql db list -g rg-simplify -s <SQL_SERVER_NAME> -o table
az sql server firewall-rule list -g rg-simplify -s <SQL_SERVER_NAME> -o table
az sql db show -g rg-simplify -s <SQL_SERVER_NAME> -n simplify_prod_db --query "{status:status, sku:currentSku.name, backupRedundancy:currentBackupStorageRedundancy}"
```

### 22.4 SQL Diagnostics (read-only)

```sql
-- Stuck uploads
SELECT GrowthSheetUploadId, Status, UploadedAt FROM dbo.GrowthSheetUploads WHERE Status = N'Processing';
-- Row counts of the largest tables
SELECT TOP 10 t.name, SUM(p.rows) AS RowCnt FROM sys.tables t
JOIN sys.partitions p ON p.object_id = t.object_id AND p.index_id IN (0,1)
GROUP BY t.name ORDER BY RowCnt DESC;
-- Active requests
SELECT r.session_id, r.status, r.command, r.wait_type, r.total_elapsed_time/1000 AS sec, t.text
FROM sys.dm_exec_requests r CROSS APPLY sys.dm_exec_sql_text(r.sql_handle) t
WHERE r.session_id <> @@SPID ORDER BY r.total_elapsed_time DESC;
```

### 22.5 Docker (local)

```bash
docker compose up --build -d                          # start prod-like stack
docker compose ps
docker logs -f simplify-app-prod
docker logs --tail 200 simplify-sqlserver-prod
docker compose restart app
docker compose stop                                   # stop, keep data
docker compose down                                   # remove containers, keep volume
docker compose -f docker-compose.dev.yml up --build   # dev stack
docker exec -it simplify-sqlserver-prod bash
```

### 22.6 Maven / Java

```bash
mvn -B compile
mvn -B test
mvn clean package -DskipTests -B --no-transfer-progress
mvn spring-boot:run
java -jar target/s-implify-server-phase2-1.0.0.jar --spring.profiles.active=prod
mvn dependency:tree
```

### 22.7 GitHub CLI

```bash
gh workflow list
gh workflow run "Deploy Backend to Production" --ref prod                         # build + deploy HEAD
gh workflow run "Deploy Backend to Production" --ref prod -f image_tag=<GOOD_SHA> # rollback / redeploy
gh run list --workflow deploy-prod.yml --limit 10
gh run watch <RUN_ID>
```

---

## 23. Roles and Responsibilities

> Named individuals/teams are **[TO BE CONFIRMED]**. The table defines the functions that must be staffed.

| Role | Responsibilities | Primary runbook sections |
|------|------------------|--------------------------|
| **Backend Developer** | Code, DB scripts, unit/integration tests, fix-forward | 6, 7, 9, 18 |
| **Tech Lead / Release Owner** | Approve releases, run/approve prod deployments, own rollback decision | 12, 14, 15 |
| **DevOps / Platform Engineer** | Pipelines, ACR, Container Apps, OIDC/identity, scaling, cost | 12, 13, 16, 17 |
| **DBA / Data Engineer** | Schema changes, performance, backup/restore, seed/academic-year setup | 9, 20, 21 |
| **Security Officer** | Secret rotation, access reviews, vulnerability triage, incident leadership for security events | 11, 19.4 |
| **Operations / Support (L1–L2)** | Monitoring, first response, upload-stuck handling, user triage | 16, 18, 19 |
| **Incident Commander (rotating)** | Coordinate Sev-1/2 response and communications | 19 |
| **Product / Data Owner** | Approve data fixes, communicate to districts, data-privacy decisions | 19.4 |
| **Frontend Team** | CORS origins, token handling, API contract changes | 5, 10 |

**RACI (summary)**

| Activity | Dev | Release Owner | DevOps | DBA | Security |
|----------|-----|---------------|--------|-----|----------|
| Production deployment | C | **A** | **R** | C | I |
| DB schema change in prod | C | A | I | **R** | I |
| Rollback | C | **A** | **R** | C | I |
| Secret rotation | I | C | **R** | C | **A** |
| Restore from backup | I | A | C | **R** | C |

---

## 24. Known Gaps and Recommendations

> All items below are **[V] observed in the repository** unless stated. **[R]** actions are proposals; **nothing has been changed**.

### P0 — Critical (act immediately)

| ID | Gap | Evidence | Risk | Recommended action |
|----|-----|----------|------|--------------------|
| **P0-1** | **`.env` is tracked in git** and present in history (commits including `7176b75`, `4c2486f`, `1978436`) despite being listed in `.gitignore` | `git ls-files .env` returns the file | Credentials (DB `sa` password, JWT secret, SMTP password) must be assumed **compromised** | Rotate every value in it **now** (SMTP, JWT, DB); `git rm --cached .env`; purge history (`git filter-repo`) if the repo is/was shared; enable GitHub secret scanning/push protection |
| **P0-2** | **Public `POST /api/auth/register/super-admin`** | `SecurityConfig` `permitAll`; `AuthService.registerSuperAdmin` has no precondition | Anyone who can reach the API can create a SuperAdmin and obtain a valid JWT | Remove from `permitAll`; restrict to authenticated SuperAdmin or a one-time bootstrap guarded by a secret/disabled flag. **Immediately audit** SuperAdmin users (§19.4 query) |
| **P0-3** | **Hard-coded DB password and a default JWT signing secret** in committed `application.properties` (and a fallback in `docker-compose.dev.yml`) | `spring.datasource.password=…`, `app.jwt.secret=${JWT_SECRET:<fallback>}` | If `JWT_SECRET` is ever unset in an environment, tokens are signed with a publicly known key ⇒ forgery of any user/role | Remove defaults; make `JWT_SECRET` and DB password mandatory (fail fast); rotate the exposed values |
| **P0-4** | **No server-side tenant (district/campus) authorization** on analytics/upload/master-data endpoints; only user/role endpoints enforce roles | No `@PreAuthorize`; `CurrentUserService` used only by auth/user services | Any authenticated user (e.g., a Teacher or another district's admin) can request another `districtId`'s student data | Enforce scope from JWT claims (`districtId`, `campusId`, `teacherId`) in a central place (method security or service guard); add tests |

### P1 — High

| ID | Gap | Evidence | Recommended action |
|----|-----|----------|--------------------|
| **P1-1** | **QA deployment targets the DEV app** with QA credentials | `deploy-azure.yml` hard-codes `simplify-server-dev` & profile `dev`; `qa` path computes `CONTAINER_APP_NAME` but never uses it | Use `${{ steps.env.outputs.CONTAINER_APP_NAME }}` and the selected profile; or remove the `qa` option until fixed |
| **P1-2** | **No automated tests** (`src/test` absent); dev pipeline uses `-DskipTests`; prod `mvn test` is vacuous | repo tree | Add unit tests for security rules, growth parsing, accountability grading, mobility query; add Testcontainers SQL Server integration tests; fail pipeline on test failure |
| **P1-3** | **Inconsistent CI auth:** dev/QA use long-lived service-principal JSON and ACR admin credentials; prod uses OIDC | workflows | Move dev/QA to OIDC + `az acr login`; disable ACR admin account |
| **P1-4** | **Uploads are not crash-safe:** staged files on ephemeral disk; no startup reconciliation; stuck `Processing` blocks deletion | `GrowthSheetUploadService`, no `ApplicationReadyEvent` handler | On startup mark stale `Processing` uploads `Failed`; or use durable queue + blob storage |
| **P1-5** | **Azure SQL network posture:** firewall rule `0.0.0.0–0.0.0.0` ("Allow Azure services"); app uses the **SQL admin login**; single admin password reused across dev/qa/prod; all environments share one server | `azure-setup.sh` | Per-environment least-privilege logins/contained users (or Managed Identity + Entra auth); private endpoint/VNet; separate server or at least separate credentials for prod |
| **P1-6** | **Resilience/capacity:** script defaults min replicas 0, max 1, 0.5 vCPU/1 GiB; serverless DB auto-pause; single instance | `azure-setup.sh` | Confirm actual prod sizing; set min replicas ≥ 1; raise memory for POI parsing; consider provisioned tier for prod |
| **P1-7** | **Backups:** local-redundancy backup storage; no defined RPO/RTO; no DR region; no restore drills | `azure-setup.sh`; docs | Configure geo-redundant backup, LTR, document RPO/RTO, schedule drills |
| **P1-8** | **Seed data contains a personal account and role assignments** | `seed_data.sql` lines ~147–340 | Split reference data from sample users; never seed users in prod; rotate that credential |
| **P1-9** | **Observability gaps:** no metrics endpoint, APM, alerts, correlation IDs, or auth audit log | §16 | Add Application Insights/OpenTelemetry, Azure Monitor alerts, structured logging, login audit events |
| **P1-10** | **`azure-setup.sh` prints all secrets** (SQL password, JWT secrets, ACR creds, SP JSON) and embeds a subscription ID | script | Write secrets directly to Key Vault/GitHub via CLI; remove echoes; parameterise the subscription |

### P2 — Medium

| ID | Gap | Recommended action |
|----|-----|--------------------|
| P2-1 | Swagger UI/OpenAPI and `/actuator/**` public in all envs (`info.env.enabled=true`) | Disable Swagger in prod or require auth; restrict actuator to health probes |
| P2-2 | No login rate-limiting/lockout; 24 h tokens with no revocation/refresh; CORS `allowedHeaders=*` with credentials | Add throttling (gateway/Bucket4j), shorter access tokens + refresh, token version/`jti` denylist |
| P2-3 | `/api/health/db` and `IllegalStateException` handler leak internal messages; `IllegalStateException` mapped to 500 for what is sometimes a conflict | Return generic messages; log details server-side; add a catch-all handler |
| P2-4 | Manual, unversioned DB migrations; `complete_schema.sql` guard makes partial applies non-recoverable; dev/QA/prod drift risk | Adopt Flyway/Liquibase; baseline from current schema |
| P2-5 | Dockerfile: full JDK in runtime image, unpinned base and apt Maven, no `HEALTHCHECK`, stale version comment | Use JRE/distroless, pin by digest, use Maven image, add HEALTHCHECK, fix comment |
| P2-6 | Trivy scan is informational; no dependency scanning | Make HIGH/CRITICAL blocking; add Dependabot/OWASP |
| P2-7 | `BUILD_GIT_SHA` not set by pipelines, so `/actuator/info` can't confirm the deployed version | Pass `--set-env-vars BUILD_GIT_SHA=$GITHUB_SHA` |
| P2-8 | Dev/QA health check can't fail the job (`\|\| true`); `sleep 90` instead of polling | Reuse prod's polling gates |
| P2-9 | Compose prod publishes SQL Server `1433` to host and uses `sa`; `trustServerCertificate=true` | Do not expose DB port; dedicated login; keep `true` only for local |
| P2-10 | DEBUG logging on dev/QA (base profile) may emit student data | Provide `application-dev/qa` overrides at INFO |
| P2-11 | Java 25 is a non-LTS release **[A]**; CI uses unpinned Maven/actions by tag | Plan LTS upgrade; pin actions to SHAs |
| P2-12 | Local `git remote` URL embeds a credential (observed in local config; not in repo content) | Switch to credential helper/SSH; revoke the embedded token |

### P3 — Low / Housekeeping

| ID | Gap | Recommended action |
|----|-----|--------------------|
| P3-1 | `postman/` and `.vscode/` directories are empty | Commit a Postman collection or remove |
| P3-2 | `JwtProperties.secret` default string `"${JWT_SECRET}"` is a literal, not a placeholder | Remove default; validate length at startup |
| P3-3 | Docs drift (Boot version comments) | Keep docs generated from `pom.xml` |
| P3-4 | No `CODEOWNERS`, PR template, or branch-protection documentation | Add and document |
| P3-5 | No change log for DB scripts or formal release notes | Introduce `CHANGELOG.md` |

### Items that could not be verified (**[TO BE CONFIRMED]** consolidated)

1. Production Container App sizing, replica counts, revision mode, probe configuration, custom domain/TLS.
2. Azure SQL tier, backup retention (PITR/LTR), redundancy, firewall/private-link state for production.
3. GitHub branch protection, `production` environment reviewers, secret/variable inventory.
4. Federated credential configuration for OIDC.
5. Alerting, dashboards, on-call roster, escalation contacts, ticketing system.
6. RPO/RTO targets and DR region strategy.
7. Document owner/approver; change-management process.
8. Whether an Azure DevOps organisation/project is used anywhere.
9. Time zone for operations/reporting.
10. Frontend hosting details (Azure Static Web Apps suggested by the dev CORS origin; **[A]**).
11. Whether the `register/super-admin` endpoint is relied upon operationally (must be confirmed before removal).
12. Whether `.env` history was ever pushed to a shared/public remote and which of its values are real.

---

## 25. References

### 25.1 Repository Files

| Path | Relevance |
|------|-----------|
| `pom.xml` | Dependencies and versions |
| `Dockerfile`, `Dockerfile.dev` | Images |
| `docker-compose.yml`, `docker-compose.dev.yml`, `DOCKER.md` | Local containers |
| `.env.example` | Variable template |
| `src/main/resources/application.properties`, `application-prod.properties` | Configuration |
| `.github/workflows/deploy-azure.yml`, `deploy-prod.yml` | CI/CD |
| `azure-setup.sh` | Azure provisioning |
| `database/complete_schema.sql`, `seed_data.sql`, `optimize_student_mobility_indexes.sql`, `drop_all_tables.sql` | Database |
| `database/docs/UPLOAD_AND_ROLLBACK.md`, `GROWTH_SHEET_UPLOAD.md`, `PRODUCTION_READINESS.md`, `GROWTH_METRICS_FOR_STAKEHOLDERS.md`, `ProjectSummary.md` | Domain/DB guidance |
| `src/main/java/com/simplify/config/SecurityConfig.java`, `JwtAuthenticationFilter.java`, `UploadWorkerConfig.java` | Security / async |
| `src/main/java/com/simplify/service/JwtService.java`, `AuthService.java`, `PasswordResetService.java` | Auth |
| `src/main/java/com/simplify/controller/GlobalExceptionHandler.java` | Error handling |
| `src/main/java/com/simplify/service/growth/GrowthSheetUploadService.java`, `GrowthSheetUploadWorker.java` | Upload pipeline |
| `README.md` | General developer guide |

### 25.2 External Documentation

- Azure Container Apps — https://learn.microsoft.com/azure/container-apps/
- Azure SQL Database backups & PITR — https://learn.microsoft.com/azure/azure-sql/database/automated-backups-overview
- GitHub OIDC with Azure — https://learn.microsoft.com/azure/developer/github/connect-from-azure-openid-connect
- Spring Boot Actuator — https://docs.spring.io/spring-boot/reference/actuator/
- Spring Security — https://docs.spring.io/spring-security/reference/
- `sqlcmd` utility — https://learn.microsoft.com/sql/tools/sqlcmd/sqlcmd-utility

---

*End of document.*
