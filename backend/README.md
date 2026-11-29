# Backend (Spring Boot)

Spring Boot 4.1.2, Java 21, Maven Wrapper. This is the authoritative backend; see `../ARCHITECTURE.md`.

Scope so far: MySQL/JPA/Flyway schema (V1-V4), deterministic budget and DTRR engines, JWT-secured REST API under `/api/v1`, notifications and feedback, and an adapter to the FastAPI AI service (advisory only; failures degrade gracefully).

## Prerequisites

- JDK 21 (`java -version`)
- Maven is **not** required; use the bundled wrapper (`mvnw.cmd`). The first run downloads Maven 3.10.0 and dependencies.
- MySQL 8.x, only to run the application (not to run the tests)

## Build and test (no database needed)

Run from the repository root in PowerShell:

```powershell
cd backend
.\mvnw.cmd clean verify
```

The tests exclude the database auto-configuration, so they pass without a MySQL server.

## Run against MySQL

Create an empty database and a least-privilege user, for example (as a MySQL admin):

```sql
CREATE DATABASE travel_accountability CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'tap_app'@'localhost' IDENTIFIED BY '<choose-a-password>';
GRANT ALL PRIVILEGES ON travel_accountability.* TO 'tap_app'@'localhost';
```

Set the connection through environment variables (no defaults exist, and none are committed), then start the app:

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/travel_accountability"
$env:DB_USERNAME = "tap_app"
$env:DB_PASSWORD = "<the-password-you-chose>"
$env:JWT_SECRET = "<at-least-32-random-characters>"   # required; the app refuses to start without it
# optional AI service: AI_SERVICE_URL (default http://localhost:8001), AI_SERVICE_INTERNAL_TOKEN (must match the AI service)
# optional: CORS_ALLOWED_ORIGINS, JWT_EXPIRATION_MINUTES, NOTIFICATION_EMAIL_FROM, SPRING_MAIL_HOST/PORT/USERNAME/PASSWORD
cd backend
.\mvnw.cmd spring-boot:run
```

On startup Flyway applies `V1__baseline.sql` through `V4__task_verification_and_indian_defaults.sql` (baseline, core domain schema, security/notifications/feedback, task verification and destination coordinates).

Check health from a second PowerShell window:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

Expected: `status` is `UP`. Only `/actuator/health` is exposed. The port is Spring's default (8080); override with `$env:SERVER_PORT` if needed.

## Layout

- `src/main/resources/application.properties` — configuration; credentials come from `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- `src/main/resources/db/migration/` — Flyway migrations. Never edit an applied migration; add a new `V<n>__*.sql`.
- `src/test/java/...` — tests

## Not yet verified

Flyway V1-V4 and Hibernate `ddl-auto=validate` were run against a real MySQL by the maintainer (see `../IMPLEMENTATION_STATUS.md`), but this is not automated: `MySqlSchemaValidationTest` is skipped in `./mvnw test` (142 tests, 0 failures, 1 skipped). Integration tests with Testcontainers or a CI MySQL service remain a pending decision.
