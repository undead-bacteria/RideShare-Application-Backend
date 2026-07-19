# RideShare Backend

A production-hardened Spring Boot backend for a ride-sharing platform: JWT auth,
driver onboarding, Haversine-based driver matching, a ride lifecycle state
machine, mocked payments, and real-time driver location over WebSocket (STOMP).

> Status: **Production MVP** — code is security- and correctness-hardened; see
> [Production deployment](#production-deployment) and [Roadmap](#roadmap-advanced)
> for the remaining ops/infra steps before real traffic.

---

## Features

- **Auth**: registration & login for `RIDER` / `DRIVER` roles, BCrypt password hashing, stateless JWT (HS256). `ADMIN` is created out-of-band.
- **Driver onboarding**: profile creation (vehicle, plate, license), online/offline availability, live GPS location.
- **Ride flow**: request → automatic/triggered matching → accept → start → complete → cancel, enforced by a strict state machine.
- **Matching**: nearest *available* driver with a known location, computed with a PostgreSQL Haversine query.
- **Payments**: fare = base + per-km (mocked gateway, ~90% success, retry support). Money stored as `BigDecimal`.
- **Real-time**: drivers push location via REST or WebSocket; riders subscribe to `/topic/ride/{rideId}/location`.
- **Rating**: riders rate the driver after a completed ride (rolling average).
- **Security**: ownership/authorization on every resource (no IDOR), CORS guarded, login brute-force throttling, no per-request DB lookup.

---

## Tech Stack

| Area | Choice |
|------|--------|
| Language / Framework | Java 17, Spring Boot 3.5 |
| Persistence | Spring Data JPA, PostgreSQL, Flyway migrations |
| Security | Spring Security, JJWT (HS256), BCrypt |
| Realtime | Spring WebSocket + STOMP (SockJS fallback) |
| Build | Maven (Lombok) |
| Tests | JUnit 5, Mockito, AssertJ |

---

## Architecture

Layered, dependency-free-of-framework-logic where possible:

```
Controller (HTTP/WS)  →  Service (business rules)  →  Repository (JPA)  →  PostgreSQL
        ↑                                                                            ↑
   GlobalExceptionHandler                                                       Flyway (schema owner)
   SecurityFilterChain / JwtAuthFilter
```

- **Entities**: `User`, `Driver`, `Ride`, `Payment` (optimistic locking via `@Version` on `Ride` and `Driver`).
- **DTOs**: `request/*` (validated) and `response/*` wrapped in `ApiResponse<T>`.
- **Security**: `SecurityConfig` (HTTP), `JwtUtils` + `JwtAuthFilter` (token), method-level `@PreAuthorize`.

---

## Requirements

- Java 17+
- Maven 3.9+
- PostgreSQL 14+ (a database is required — Flyway manages the schema)
- (For production) a reverse proxy (Nginx / LB) terminating TLS

---

## Getting Started

### 1. Database

Create an empty database; Flyway creates the schema on startup:

```sql
CREATE DATABASE rideshare_db;
```

### 2. Environment variables

Copy `.env.example` to `.env` and fill in real values (never commit a populated `.env`):

```bash
cp .env.example .env
```

| Variable | Required | Default | Description |
|----------|----------|---------|-------------|
| `JWT_SECRET` | yes | — | **Base64-encoded 256-bit (32-byte)** key. Generate: `openssl rand -base64 32` |
| `JWT_EXPIRATION_MS` | no | `86400000` | Token lifetime (24h) |
| `DB_URL` | no | `jdbc:postgresql://localhost:5432/rideshare_db` | JDBC URL |
| `DB_USERNAME` | no | `postgres` | DB user |
| `DB_PASSWORD` | no | `your_password_here` | DB password |
| `ALLOWED_ORIGINS` | no | `http://localhost:3000` | Comma-separated CORS origins (**no `*` in prod**) |
| `SERVER_PORT` | no | `8080` | HTTP port |

> The app **fails fast at startup** if `JWT_SECRET` is missing/invalid — it must decode to ≥32 bytes.

### 3. Run

```bash
# default profile (dev)
./mvnw spring-boot:run

# production profile
SPRING_PROFILES_ACTIVE=prod ./mvnw spring-boot:run
```

Health/ready checks, actuator, etc. are not enabled by default — add `spring-boot-starter-actuator` for production observability.

---

## API Reference

All requests (except `/api/auth/**` and `/ws/**`) need
`Authorization: Bearer <token>`. Errors return a consistent envelope:

```json
{ "success": false, "message": "<human-readable>", "data": null }
```

### Auth — `/api/auth`

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/auth/register` | public | Register `RIDER`/`DRIVER` (ADMIN blocked). Returns JWT. |
| POST | `/api/auth/login` | public | Login. Returns JWT. Throttled after 5 failures / 15 min. |

### Drivers — `/api/drivers`

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/api/drivers/register` | DRIVER | Create driver profile (vehicle, plate, license). |
| PATCH | `/api/drivers/availability` | DRIVER | Go online/offline (location **required** to go online). |
| GET | `/api/drivers/profile` | DRIVER | Own profile. |
| GET | `/api/drivers/{id}` | self / ADMIN | Driver profile (PII restricted to owner/admin). |
| GET | `/api/drivers/available` | ADMIN | List available drivers. |

### Rides — `/api/rides`

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/api/rides/request` | RIDER | Request a ride; auto-matches a driver if one is available. |
| GET | `/api/rides/{id}` | owner / ADMIN | Ride details (rider/driver only). |
| PATCH | `/api/rides/{id}/status` | rider/driver/admin | State transition (validated). |
| POST | `/api/rides/{id}/match` | RIDER / ADMIN | Trigger matching for a `REQUESTED` ride. |
| GET | `/api/rides/history/rider` | RIDER | Rider's ride history. |
| GET | `/api/rides/history/driver/{driverId}` | self / ADMIN | Driver's ride history. |
| POST | `/api/rides/{id}/rate` | RIDER | Rate the driver (1–5) after `COMPLETED`. |

**Allowed transitions**: `REQUESTED → ACCEPTED` (driver) · `ACCEPTED → ONGOING` (driver) ·
`ONGOING → COMPLETED` (driver) · `REQUESTED/ACCEPTED → CANCELLED` (rider/driver/admin).
Completing or cancelling re-enables the driver; completing increments `totalRides` and updates `rating`.

### Payments — `/api/payments`

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/payments/initiate` | authenticated (ride owner) | Charge a `COMPLETED` ride. |
| POST | `/api/payments/{id}/retry` | authenticated | Retry a `FAILED` payment. |
| GET | `/api/payments/ride/{rideId}` | authenticated (ride owner) | Payment details. |
| GET | `/api/payments/estimate/{rideId}` | authenticated (ride owner) | Fare preview. |

### Location — `/api/location`

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/api/location/update` | DRIVER | Push GPS (REST fallback for WebSocket). |
| GET | `/api/location/ride/{rideId}/driver` | RIDER | Poll driver's last known location. |

---

## Real-time (WebSocket)

Connect to `ws://<host>/ws` (SockJS at the same path). Send the JWT in the
STOMP `CONNECT` headers as `Authorization: Bearer <token>`.

- **Driver →** `SEND /app/location.update` `{ "latitude": ..., "longitude": ..., "rideId": <optional> }`
- **Rider ←** subscribe `SUBSCRIBE /topic/ride/{rideId}/location`

Subscriptions are ownership-checked by `RideSubscriptionInterceptor` (only the
ride's rider or assigned driver may listen).

> The in-memory broker only works on a **single instance**. For multiple
> instances behind a load balancer, switch `WebSocketConfig` to
> `enableStompBrokerRelay(...)` (RabbitMQ/Redis).

---

## Fare & Matching

- **Fare** (NPR): `amount = 100.00 + distanceKm × 50.00`, rounded to 2 decimals (`BigDecimal`).
- **Distance**: great-circle (Haversine) between pickup and drop.
- **Matching**: native PostgreSQL query selecting the nearest driver where
  `available = true` **and** a current location is set, ordered by distance
  (`acos` clamped to avoid `NaN`). A driver must share location to go online.

---

## Security Model

- Stateless JWT; no server-side sessions.
- Token embeds `userId` + `role`; the filter rebuilds the principal from claims (no DB hit per request). Legacy tokens fall back to a DB load.
- Every resource endpoint enforces ownership (rider / assigned driver / admin) — no insecure direct object references.
- `DriverResponse` PII (email/phone/license) is restricted to the owner/admin.
- CORS: explicit origins only; `*` + credentials is rejected.
- Login throttling: 5 failures / 15 min per account → HTTP 429.
- `ddl-auto: validate` — Hibernate never mutates the schema; Flyway owns it.

---

## Testing

```bash
./mvnw test
```

- `RideServiceImplTest` — matching, state machine, duplicate-ride guard, rating.
- `AuthServiceImplTest` — duplicate-email (409), admin block, email normalization.
- `LoginAttemptServiceTest` — brute-force lock + reset.

> `RideshareBackendApplicationTests.contextLoads` requires a live PostgreSQL
> (Flyway). Run it in CI with Testcontainers or a provided DB. See [Roadmap](#roadmap-advanced).

---

## Production Deployment

Before serving real users:

1. Run against a **real PostgreSQL**; confirm Flyway migrations (`V1`, `V2`) applied.
2. Inject secrets from a secret manager — not a `.env` on the host.
3. Terminate **TLS** at a reverse proxy; the app trusts `X-Forwarded-*` (`forward-headers-strategy: framework` in `application-prod.yaml`).
4. Set `SPRING_PROFILES_ACTIVE=prod` and explicit `ALLOWED_ORIGINS` (no `*`).
5. Add email/phone verification + password reset (signup currently allows takeover).
6. Add edge rate limiting / WAF; the in-memory login throttle is single-instance only.
7. Add observability (actuator, metrics, structured logs, tracing) and CI running the full suite.

---

## Roadmap (Advanced)

To evolve this from a production MVP into an advanced, operable platform:

- **Scale**: Redis cache (user/location) + Redis-backed login throttle; STOMP relay for multi-instance WebSocket; PostGIS for geospatial queries.
- **Integrations**: real payment gateway (Khalti/Esewa) with webhooks + idempotency; email/phone verification; push/SMS notifications; ETA & surge pricing.
- **Architecture**: event-driven core (domain events → Kafka) decoupling matching/billing/notifications; CQRS read models + paginated histories; API versioning + OpenAPI docs; audit logging + soft deletes.
- **Resilience**: Resilience4j circuit breakers/timeouts; graceful degradation.
- **Observability**: Micrometer + Prometheus + Grafana; JSON logs; distributed tracing (Zipkin).
- **Delivery**: Dockerfile + docker-compose; Testcontainers in tests; GitHub Actions CI/CD; K8s manifests.
- **Security**: JWT refresh tokens with rotation + blacklist; MFA; security headers (CSP/HSTS); gateway-level rate limiting (Bucket4j); OWASP dependency scanning in CI.

---

## License

For demonstration / learning use. Add an explicit license before distributing.
