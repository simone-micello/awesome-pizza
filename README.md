# Awesome Pizza — Order Management API

Backend REST service for **Awesome Pizza** to manage guest pizza orders, FIFO kitchen queuing, single-order-at-a-time preparation, and role-protected kitchen operations.

## Prerequisites

- **Java 21** (JDK 21, for local execution without Docker)
- **Docker** & **Docker Compose** (for running the full containerized stack and Testcontainers integration tests)

## Quick Start

Create your local environment file from the tracked template (`.env` is git-ignored and excluded from Docker build context):
```bash
cp .env.example .env
```

### Option 1: Full Containerized Stack (App + PostgreSQL)
```bash
docker compose up --build -d
```
This builds the multi-stage layered `Dockerfile` and starts PostgreSQL 16 + the Spring Boot API on `${APP_PORT}` (`8080` by default) once the database healthcheck passes.

### Option 2: Local Development (PostgreSQL in Docker + Maven)
Start only PostgreSQL:
```bash
docker compose up -d postgres
```

Run the application locally (Spring Boot loads `.env` via `optional:file:.env[.properties]`):
```bash
./mvnw spring-boot:run
```

Run the full test suite (unit, `@WebMvcTest` with security slices, `ArchUnit`, and PostgreSQL Testcontainers integration & concurrency tests):
```bash
./mvnw test
```

> Note: If your default system `java` or `~/.mavenrc` points to a different JDK version, run with `MAVEN_SKIP_RC=1 JAVA_HOME=/path/to/jdk-21 ./mvnw ...`.

Once running, interactive API documentation and health probes are available at:
- Swagger UI: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- OpenAPI spec: [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- Actuator health: [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)

## Authentication & Access Control

- **Customer endpoints (`/api/v1/orders/**`), OpenAPI/Swagger UI, and `/actuator/health`** are publicly accessible without registration.
- **Kitchen endpoints (`/api/v1/kitchen/**`)** are stateless and protected via HTTP Basic authentication requiring the `PIZZAIOLO` role.
- Default local credentials and ports (configured in `.env` from `.env.example`):
  - `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT`
  - `APP_PORT` (default: `8080`)
  - `KITCHEN_USERNAME` (default: `pizzaiolo`)
  - `KITCHEN_PASSWORD` (default: `awesome-kitchen-pass`)
- Unauthenticated or unauthorized requests return standardized **RFC 7807 `ProblemDetail`** responses (`401 Unauthorized` / `403 Forbidden`). In Swagger UI, click **Authorize** (`basicAuth`) to invoke kitchen endpoints directly.

## API Usage (`curl` Examples)

### 1. Place a pizza order (Customer — Public, supports optional `Idempotency-Key`)
```bash
curl -s -X POST http://localhost:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 550e8400-e29b-41d4-a716-446655440000" \
  -d '{
    "customerName": "Mario Rossi",
    "notes": "Extra crispy",
    "items": [
      { "pizzaName": "Margherita", "quantity": 2, "notes": "Extra basil" },
      { "pizzaName": "Diavola", "quantity": 1 }
    ]
  }'
```
Response (`201 Created` on first submission, `200 OK` on matching replay with the same `Idempotency-Key`, `409 Conflict` if reused with a different payload; `Location: /api/v1/orders/AP-...`):
```json
{
  "orderCode": "AP-7K9M2P4X8Q3W",
  "customerName": "Mario Rossi",
  "notes": "Extra crispy",
  "status": "PENDING",
  "items": [
    { "pizzaName": "Margherita", "quantity": 2, "notes": "Extra basil" },
    { "pizzaName": "Diavola", "quantity": 1, "notes": null }
  ],
  "createdAt": "2026-12-09T10:00:00Z",
  "startedAt": null,
  "completedAt": null
}
```

### 2. Track an order by code (Customer — Public)
```bash
curl -s http://localhost:8080/api/v1/orders/AP-7K9M2P4X8Q3W
```

### 3. View the FIFO pending queue (Kitchen — `PIZZAIOLO` role)
```bash
curl -s -u pizzaiolo:awesome-kitchen-pass http://localhost:8080/api/v1/kitchen/orders/queue
```

### 4. View the currently active order (Kitchen — `PIZZAIOLO` role)
```bash
curl -s -i -u pizzaiolo:awesome-kitchen-pass http://localhost:8080/api/v1/kitchen/orders/current
```
Returns `200 OK` with the active order, or `204 No Content` if no order is `IN_PROGRESS`.

### 5. Take the next pending order (Kitchen — `PIZZAIOLO` role)
```bash
curl -s -u pizzaiolo:awesome-kitchen-pass -X POST http://localhost:8080/api/v1/kitchen/orders/next
```
Transitions the oldest `PENDING` order to `IN_PROGRESS`. Calling it again while an order is already `IN_PROGRESS` returns `409 Conflict` (`ProblemDetail`).

### 6. Complete the current order (Kitchen — `PIZZAIOLO` role)
```bash
curl -s -u pizzaiolo:awesome-kitchen-pass -X POST http://localhost:8080/api/v1/kitchen/orders/AP-7K9M2P4X8Q3W/complete
```
Transitions the order from `IN_PROGRESS` to `COMPLETED`. Invalid transitions (e.g., completing a `PENDING` or already `COMPLETED` order) return `409 Conflict`.
