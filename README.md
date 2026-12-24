# Mini Subscription & Billing Engine

A production-style, B2B SaaS subscription & billing backend (Chargebee-inspired) built with **Java 21**, **Spring Boot 4.2.1**, **PostgreSQL 16**, and **Redis 7**. Uses dummy currency and simulated payments — no live Stripe/Razorpay integrations, no real card numbers.

## Table of Contents
- [Architecture Highlights](#architecture-highlights)
- [Entity Relationship Diagram](#entity-relationship-diagram)
- [Auth Model](#auth-model)
- [Local Setup](#local-setup)
- [API Endpoints](#api-endpoints)
- [Curl Examples — Full Flow](#curl-examples---full-flow)
- [Design Decisions & Future Evolution (v2)](#design-decisions--future-evolution-v2)
- [Tech Stack](#tech-stack)

---

## Architecture Highlights

| Concern | Implementation |
|---------|---------------|
| **Money** | Integer minor units (`long amountCents` / `BIGINT amount_cents`). Never `float`/`double`. |
| **DTOs** | Java `record` request/response DTOs with Jakarta Bean Validation. JPA entities are never exposed directly. |
| **Tenant ownership** | A merchant/customer can only view or act on their own subscriptions, invoices, and payments. |
| **Idempotency** | `Idempotency-Key` header on payments. Redis fast-path + Postgres backing store. Same key + same payload = cached response. Same key + different payload = `409 Conflict`. |
| **Locking** | `@Version` optimistic locking on subscriptions/invoices. `SELECT ... FOR UPDATE` (pessimistic write lock) on invoice during payment to prevent double-charging. |
| **Webhooks** | Transactional outbox: `webhook_events` row created in the same DB transaction as the payment. `@Scheduled` dispatcher polls pending events with capped exponential backoff (10s → 30s → 2m → 10m → DEAD after 5 attempts). HMAC-SHA256 signed payloads (`X-Billing-Signature`). |
| **Rate limiting** | Redis sliding-window (`ZREMRANGEBYSCORE`, `ZCARD`, `ZADD`) keyed by `X-API-Key`. Default 20 req / 60s. Overflow returns `429 Too Many Requests` + `Retry-After`. |
| **Auth** | `X-Admin-Key` header for setup routes (customers, plans). Hashed `X-API-Key` header for billing routes (subscriptions, invoices, payments). Stateless sessions. |
| **Errors** | Uniform `@RestControllerAdvice` returning `{ "code", "message", "timestamp" }`. |
| **Docs** | Swagger UI via `springdoc-openapi` at `/swagger-ui.html` (local/dev profile only). |

---

## Entity Relationship Diagram

```mermaid
erDiagram
    users ||--o{ customers : "has"
    customers ||--o{ subscriptions : "owns"
    customers ||--o{ invoices : "owns"
    customers ||--o{ payments : "makes"
    customers ||--o{ webhook_events : "receives"
    plans ||--o{ subscriptions : "defines"
    subscriptions ||--o{ invoices : "generates"
    invoices ||--o{ payments : "has"
    invoices ||--o{ webhook_events : "triggers"

    users {
        UUID id PK
        string email UK
        string password_hash
        string role "ROLE_USER / ROLE_ADMIN"
        UUID customer_id FK nullable
        datetime created_at
        datetime updated_at
    }

    customers {
        UUID id PK
        string email UK
        string name
        string api_key_hash UK
        string webhook_url
        string webhook_secret
        datetime created_at
    }

    plans {
        UUID id PK
        string code UK
        string name
        long price_cents
        enum billing_cycle "MONTHLY / YEARLY"
        boolean active
        datetime created_at
    }

    subscriptions {
        UUID id PK
        UUID customer_id FK
        UUID plan_id FK
        enum status "ACTIVE / PAST_DUE / CANCELED"
        datetime current_period_start
        datetime current_period_end
        int version "@Version optimistic lock"
        datetime created_at
        datetime updated_at
    }

    invoices {
        UUID id PK
        UUID subscription_id FK
        UUID customer_id FK
        long amount_cents
        enum status "OPEN / PAID / VOID"
        datetime due_date
        int version "@Version optimistic lock"
        datetime created_at
        datetime updated_at
    }

    payments {
        UUID id PK
        UUID invoice_id FK
        UUID customer_id FK
        long amount_cents
        enum status "SUCCEEDED / FAILED"
        string idempotency_key UK
        datetime created_at
    }

    idempotency_keys {
        string key PK
        string request_hash
        int response_status
        jsonb response_body
        datetime created_at
        datetime expires_at
    }

    webhook_events {
        UUID id PK
        UUID customer_id FK
        enum event_type "INVOICE_PAID / INVOICE_PAYMENT_FAILED"
        jsonb payload
        string target_url
        enum status "PENDING / DELIVERED / DEAD"
        int attempt_count
        datetime next_retry_at
        string last_error
        datetime created_at
        datetime updated_at
    }
```

---

## Auth Model

### `X-Admin-Key` (Setup Routes)
Used for operator setup: `POST /api/v1/customers` and `POST /api/v1/plans`. The key is read from the `BILLING_ADMIN_KEY` environment variable. No hardcoded default — if the env var is unset, setup routes reject all requests with `401 Unauthorized`.

### Hashed `X-API-Key` (Billing Routes)
Used for machine-to-machine billing API: `POST /api/v1/subscriptions`, `POST /api/v1/subscriptions/{id}/upgrade`, `GET /api/v1/customers/{id}/invoices`, `POST /api/v1/invoices/{id}/pay`, and related endpoints. Customers are created with a raw API key (returned once), and only the SHA-256 hash is stored in the database. The filter validates the key, extracts the customer ID, and enforces tenant ownership — a key belonging to customer A cannot access customer B's resources (`403 Forbidden`).

### JWT / Human Login
Intentionally **out of scope for v1**. No `/api/v1/auth/register` or `/api/v1/auth/login` endpoints exist. The `users` table is retained in the schema as a future placeholder for operator JWT auth (RBAC, `ROLE_ADMIN`, etc.) but is not wired into any code path.

---

## Local Setup

### Prerequisites
- Docker Desktop (for PostgreSQL 16 + Redis 7)
- Java 21
- Maven Wrapper (`./mvnw`)

### 1. Start infrastructure
```bash
docker compose up -d
```

This starts:
- PostgreSQL 16 on `localhost:5432` (user: `billing`, pass: `billing`, db: `billing_db`)
- Redis 7 on `localhost:6379`

### 2. Environment variables

Create a `.env` or export these before running the app:

| Variable | Required | Default | Description |
|----------|----------|---------|-------------|
| `DB_HOST` | No | `localhost` | PostgreSQL host |
| `DB_PORT` | No | `5432` | PostgreSQL port |
| `DB_NAME` | No | `billing_db` | Database name |
| `DB_USER` | No | `billing` | Database username |
| `DB_PASSWORD` | No | `billing` | Database password |
| `REDIS_HOST` | No | `localhost` | Redis host |
| `REDIS_PORT` | No | `6379` | Redis port |
| `SERVER_PORT` | No | `8080` | App port |
| `BILLING_ADMIN_KEY` | **Yes** | *(none)* | Admin key for setup routes (customers, plans) |

### 3. Run the application

```bash
export BILLING_ADMIN_KEY="my-secret-admin-key"
./mvnw spring-boot:run
```

### 4. Access
- **Swagger UI:** `http://localhost:8080/swagger-ui.html` (only with `spring.profiles.active=local`)
- **API docs:** `http://localhost:8080/v3/api-docs` (only with `spring.profiles.active=local`)
- **Actuator health:** `http://localhost:8080/actuator/health`

### 5. Run tests
```bash
./mvnw test
```

---

## API Endpoints

### Customers & Plans (Setup — `X-Admin-Key`)
| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `POST` | `/api/v1/customers` | `X-Admin-Key` | Create customer (returns raw API key once) |
| `GET` | `/api/v1/customers/{id}` | `X-API-Key` | Get customer by ID |
| `POST` | `/api/v1/plans` | `X-Admin-Key` | Create a pricing plan |
| `GET` | `/api/v1/plans` | None | List all plans |
| `GET` | `/api/v1/plans/{id}` | None | Get plan by ID |

### Subscriptions & Invoices (Billing — `X-API-Key`)
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/v1/subscriptions` | Create subscription + first OPEN invoice (transactional) |
| `POST` | `/api/v1/subscriptions/{id}/upgrade` | Upgrade plan with optimistic locking |
| `POST` | `/api/v1/subscriptions/{id}/cancel` | Cancel subscription |
| `GET` | `/api/v1/customers/{id}/invoices?status=OPEN` | List customer invoices |

### Payments (Billing — `X-API-Key` + `Idempotency-Key`)
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/v1/invoices/{id}/pay` | Pay invoice (idempotent, pessimistic lock) |

---

## Curl Examples — Full Flow

### 1. Create a plan (setup — X-Admin-Key)
```bash
curl -X POST http://localhost:8080/api/v1/plans \
  -H "X-Admin-Key: my-secret-admin-key" \
  -H "Content-Type: application/json" \
  -d '{"code":"starter","name":"Starter Plan","priceCents":999,"billingCycle":"MONTHLY","active":true}'
```

### 2. Create a customer (setup — X-Admin-Key, returns raw API key once)
```bash
curl -X POST http://localhost:8080/api/v1/customers \
  -H "X-Admin-Key: my-secret-admin-key" \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","name":"Alice Smith"}'
```

Response:
```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "email": "alice@example.com",
  "name": "Alice Smith",
  "apiKey": "sk_live_abc123def456",
  "createdAt": "2024-01-15T10:30:00"
}
```

> The raw API key is shown **once** on creation. Store it securely — only the SHA-256 hash is kept in the database.

### 3. Create a subscription (billing — X-API-Key)
```bash
curl -X POST http://localhost:8080/api/v1/subscriptions \
  -H "X-API-Key: sk_live_abc123def456" \
  -H "Content-Type: application/json" \
  -d '{"customerId":"550e8400-e29b-41d4-a716-446655440000","planId":"<plan-uuid>"}'
```

### 4. Pay the invoice (billing — X-API-Key + Idempotency-Key)
```bash
curl -X POST http://localhost:8080/api/v1/invoices/<invoice-id>/pay \
  -H "X-API-Key: sk_live_abc123def456" \
  -H "Idempotency-Key: pay-inv-001" \
  -H "Content-Type: application/json" \
  -d '{"amountCents":999}'
```

### 5. Replay the same payment (idempotent — returns cached response)
```bash
curl -X POST http://localhost:8080/api/v1/invoices/<invoice-id>/pay \
  -H "X-API-Key: sk_live_abc123def456" \
  -H "Idempotency-Key: pay-inv-001" \
  -H "Content-Type: application/json" \
  -d '{"amountCents":999}'
```
> Returns the same cached response — no double charge.

### 6. Same key, different amount → 409 Conflict
```bash
curl -X POST http://localhost:8080/api/v1/invoices/<invoice-id>/pay \
  -H "X-API-Key: sk_live_abc123def456" \
  -H "Idempotency-Key: pay-inv-001" \
  -H "Content-Type: application/json" \
  -d '{"amountCents":500}'
```
> Response: `409 Conflict` — idempotency key already used with a different payload.

### 7. Missing X-API-Key → 401 Unauthorized
```bash
curl -X POST http://localhost:8080/api/v1/subscriptions \
  -H "Content-Type: application/json" \
  -d '{"customerId":"...","planId":"..."}'
```
> Response: `401 Unauthorized` — missing X-API-Key header.

### 8. Cross-customer access → 403 Forbidden
```bash
# Customer A's key trying to access Customer B's invoice
curl -X POST http://localhost:8080/api/v1/invoices/<customer-b-invoice-id>/pay \
  -H "X-API-Key: sk_live_customer_a_key" \
  -H "Idempotency-Key: pay-inv-002" \
  -H "Content-Type: application/json" \
  -d '{"amountCents":999}'
```
> Response: `403 Forbidden` — customer does not own this resource.

### 9. Trigger rate limit → 429 Too Many Requests
```bash
for i in $(seq 1 21); do
  curl -s -o /dev/null -w "%{http_code}\n" \
    -H "X-API-Key: sk_live_abc123def456" \
    http://localhost:8080/api/v1/plans
done
```
> The 21st request returns `429 Too Many Requests` with `Retry-After: 60`.

---

## Design Decisions & Future Evolution (v2)

### 1. Transactional Outbox for Webhooks
**Why:** If we called the customer's webhook endpoint directly inside the payment transaction and it failed, we'd have no record of the failed notification and no way to retry.

**How:** A `webhook_events` row is inserted in the **same transaction** as the payment. The `WebhookDispatcherWorker` polls for `PENDING` events and retries with exponential backoff. If the customer's endpoint is down, the event stays `PENDING` and is retried later. After 5 failures it moves to `DEAD`.

**Tradeoff:** Polling every 5 seconds is simple and crash-safe, but not the most efficient for low traffic. An event-driven approach (Spring `ApplicationEvent` after commit) could replace polling, but you'd still need a scheduled sweeper for crash recovery.

### 2. Pessimistic Write Lock on Invoice Payment
**Why:** Two concurrent requests paying the same invoice could both read `OPEN`, both call the payment gateway, and both charge the customer.

**How:** `SELECT ... FOR UPDATE` inside `@Transactional` locks the invoice row until the transaction commits. Only one thread can process the payment at a time.

**Tradeoff:** Slightly lower concurrency on hot invoices, but correctness is more important than throughput for payments.

### 3. Idempotency via Redis + Postgres
**Why:** Network retries can cause the same payment to be sent twice. Redis provides sub-millisecond cache lookups; Postgres provides durable storage if Redis is lost.

**How:** Request hash (invoiceId + idempotencyKey + amountCents) is stored with the response. Same key + same hash returns cached result. Same key + different hash returns `409 Conflict` to catch client bugs.

### 4. Money as Integer Cents
**Why:** Floating-point (`double`) cannot represent currency precisely (e.g., `0.1 + 0.2 ≠ 0.3` in binary floating point).

**How:** All amounts are stored and transmitted as `long` cents. Display logic divides by 100 for presentation.

### Future Evolution (v2)
- **JWT Auth:** Add `/api/v1/auth/register` and `/api/v1/auth/login` using `JwtEncoder`/`JwtDecoder` with BCrypt-hashed passwords. Wire up the `users` table for operator RBAC (`ROLE_ADMIN`, `ROLE_USER`).
- **Multi-tenancy:** Add `organizations` table with `organization_id` foreign key on `customers`, `plans`, `subscriptions`, `invoices`, `payments`. Scope all queries by `organization_id` for true multi-tenant isolation.
- **API Key Rotation:** Implement `POST /api/v1/customers/{id}/api-key/rotate` (JWT required per spec).
- **Event-driven Webhooks:** Replace polling with Spring `ApplicationEvent` after transaction commit, keeping a scheduled sweeper for crash recovery.

---

## Tech Stack

- **Java 21**
- **Spring Boot 4.2.1** (Maven)
- **PostgreSQL 16** — source of truth for billing records
- **Redis 7** — idempotency fast-path + sliding-window rate limiter
- **Spring Security** — stateless filter chain, no sessions
- **Spring Data JPA** — Hibernate with PostgreSQL
- **JUnit 5 + Mockito** — testing
- **Lombok** — boilerplate reduction
- **springdoc-openapi** — Swagger UI
- **Docker Compose** — local infrastructure

