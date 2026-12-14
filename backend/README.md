# Simplify Server Phase 2

REST API for the Simplify education platform. It provides district, campus,
student growth, attendance, accountability, assessment, standards, and upload
workflows backed by Microsoft SQL Server.

## Technology

- Java 25
- Spring Boot 4.1.0
- Spring Web, Data JPA, Validation, Security, and Actuator
- Microsoft SQL Server
- JWT authentication
- SpringDoc OpenAPI / Swagger UI
- Apache POI for Excel uploads
- Maven and Docker

## Prerequisites

For local Maven development:

- JDK 25
- Maven 3.6+
- Microsoft SQL Server on port `1433`

Alternatively, install Docker with Docker Compose to run the application and
database together.

## Database setup

Hibernate is configured with `ddl-auto=validate`; it validates the schema but
does not create or migrate it.

1. Create a SQL Server database named `simplify_db`.
2. Run `database/complete_schema.sql` against that database.
3. Run `database/seed_data.sql`.

`database/drop_all_tables.sql` is available for destructive local resets.

## Configuration

Local defaults are in `src/main/resources/application.properties`. Override
secrets and environment-specific values instead of committing them.

Important settings:

| Setting / environment variable | Purpose |
| --- | --- |
| `SPRING_DATASOURCE_URL` | SQL Server JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Database password |
| `JWT_SECRET` | JWT signing secret; use a long random value |
| `BUILD_GIT_SHA` | Optional build identifier shown by Actuator |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile |

Other defaults:

- Server port: `8080`
- Maximum multipart request/file size: `50MB`
- JWT lifetime: 24 hours
- Password-reset lifetime: 1 hour
- Root logging: `INFO`
- Application logging: `DEBUG`

## Run locally with Maven

Ensure SQL Server is running and the schema has been initialized, then:

```bash
mvn clean install
mvn spring-boot:run
```

Or run the packaged application:

```bash
java -jar target/s-implify-server-phase2-1.0.0.jar
```

## Run with Docker

```bash
cp .env.example .env
# Set MSSQL_SA_PASSWORD and JWT_SECRET in .env
docker compose up --build -d
```

The first Docker startup still requires the database initialization described
above.

Useful commands:

```bash
docker compose logs -f app
docker compose down
docker compose -f docker-compose.dev.yml up --build
```

See `DOCKER.md` for production and live-development details.

## Authentication

Most `/api/**` routes require:

```http
Authorization: Bearer <jwt-token>
```

Public routes:

- `POST /api/auth/login`
- `POST /api/auth/register/super-admin`
- `POST /api/auth/forgot-password`
- `POST /api/auth/reset-password`
- `/actuator/**`
- Swagger and OpenAPI endpoints

Example login:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@example.com","password":"your-password"}'
```

## API documentation and health

After startup:

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- Public health: http://localhost:8080/actuator/health
- Build information: http://localhost:8080/actuator/info
- Application health: http://localhost:8080/api/health (JWT required)
- Database health: http://localhost:8080/api/health/db (JWT required)

Swagger is configured with Bearer JWT authentication. Use **Authorize** in the
Swagger UI to call protected endpoints.

## Main API areas

- Authentication, users, and roles
- States, districts, campuses, campus categories, and district academies
- Academic years, quarters, grades, subjects, and campus grades
- Growth sheet uploads, growth metrics, and student growth records
- Accountability scoring and cut-point-backed growth grades
- Campus and individual attendance
- CCMR
- Student standards
- Teacher assessments and teachers
- Raw score uploads

Use Swagger UI for the current request/response schemas and endpoint list.

## File uploads

Upload APIs accept CSV and/or `.xlsx` files depending on the workflow. The
server supports files up to `50MB`.

Student standards Excel uploads process every visible worksheet. Each valid
worksheet must contain its own required header row. Empty, hidden, or invalid
worksheets are skipped.

## API response format

API controllers use the shared `ApiResponse<T>` wrapper:

```json
{
  "statusCode": 200,
  "message": "Success",
  "data": {}
}
```

Typical factory methods:

```java
ApiResponse.success(data);
ApiResponse.success("Custom message", data);
ApiResponse.success(201, "Created", data);
ApiResponse.error(400, "Bad Request");
```

## Project structure

```text
.
├── database/                 # Complete schema, seeds, reset script, DB docs
├── postman/                  # Postman assets
├── src/main/java/com/simplify/
│   ├── config/               # Security, OpenAPI, async configuration
│   ├── controller/           # REST controllers
│   ├── dto/                  # API request/response models
│   ├── entity/               # JPA entities
│   ├── repository/           # JPA and JDBC persistence
│   ├── security/             # JWT authentication
│   └── service/              # Domain and upload services
├── src/main/resources/
│   └── application.properties
├── Dockerfile
├── Dockerfile.dev
├── docker-compose.yml
├── docker-compose.dev.yml
├── DOCKER.md
└── pom.xml
```

## Deployment

`.github/workflows/deploy-azure.yml` builds and deploys the application to
Azure Container Apps. Azure credentials, database values, registry credentials,
and `DEV_JWT_SECRET` must be configured as GitHub secrets. See
`azure-setup.sh` and the workflow for the current deployment configuration.

## Tests

Run tests _ with:

```bash
mvn test
```

## License

This project is part of Simplify Server Phase 2.
