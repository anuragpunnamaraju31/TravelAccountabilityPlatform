# ARCHITECTURE

Status: **design only — no code exists yet.** This describes the intended architecture; details will be refined as phases are implemented.

## Overview

```
 ┌──────────────┐  HTTPS/JSON   ┌────────────────────┐   HTTP/JSON   ┌──────────────────┐
 │ React + TS   │ ────────────▶ │ Spring Boot (Java) │ ────────────▶ │ FastAPI (Python) │
 │ (Vite)       │ ◀──────────── │ system of record   │ ◀──────────── │ AI processing    │
 └──────────────┘               └─────────┬──────────┘               └────────┬─────────┘
                                          │ JDBC (Flyway-managed)             │
                                    ┌─────▼─────┐                    FAISS index (RAG phase only)
                                    │   MySQL   │
                                    └───────────┘
```

## Component responsibilities

### Frontend (React, TypeScript, Vite)
- User interface: trip planning, task lists, budget views, readiness/blocker display, recovery suggestions.
- Calls Spring Boot REST API only. Holds no business rules beyond input ergonomics; displays values computed by the backend.
- Stores the JWT per the auth phase design (storage approach to be decided and documented then).

### Backend (Java 21, Spring Boot) — authoritative
- Owns the REST API, validation, authentication/authorisation (Spring Security + JWT, later phase).
- Owns all deterministic business logic: budget, deadlines, task dependencies, task state, accountability, readiness score, blocker detection, recovery feasibility checks.
- Sole writer to MySQL. Applies schema through Flyway.
- Calls FastAPI for AI tasks, validates and sanitises responses, and applies effects only via deterministic services after user confirmation.
- Must remain functional when FastAPI is unavailable.

### AI service (Python, FastAPI)
- Stateless AI processing: e.g. draft plan suggestions, task extraction from free text, explanation of blockers, retrieval-augmented answers (later).
- Receives the context it needs in each request from Spring Boot; has no database access and no authority over data.
- Returns structured (Pydantic-validated) suggestions, never direct state changes.
- FAISS is added only when the RAG feature starts; the index is a derived, rebuildable artifact, not a source of truth.

### Database (MySQL)
- Authoritative store for transactional data. Schema versioned via Flyway migrations (`backend/src/main/resources/db/migration`, once scaffolded).

## API flow

1. **Standard request:** React → Spring Boot (JWT in `Authorization` header, once auth exists) → service layer → MySQL → DTO response.
2. **AI-assisted request:** React → Spring Boot → (loads context from MySQL) → FastAPI → structured suggestion → Spring Boot validates → returned to React as a *proposal* → user confirms → Spring Boot applies via deterministic service → MySQL.
3. **Failure handling:** FastAPI timeout/error → Spring Boot returns a clear "suggestion unavailable" result; no partial state change.

The Spring↔FastAPI contract (endpoints, schemas, timeouts, auth between services) will be documented in `docs/` when first implemented. Internal service-to-service authentication is an open decision.

## Data ownership

| Data | Owner | Notes |
|---|---|---|
| Users, trips, tasks, dependencies, budgets, expenses, accountability records | Spring Boot / MySQL | Authoritative |
| Readiness scores, blockers | Spring Boot (computed deterministically) | Derived; may be persisted or computed on demand — to decide |
| AI suggestions | Transient (Spring Boot may log/store for audit if approved) | Never authoritative |
| FAISS index / embeddings | AI service | Derived and rebuildable; RAG phase only |

## Domain boundaries (tentative)

- **Identity & Access** — users, authentication, authorisation.
- **Trip Planning** — trips, destinations, dates, travellers.
- **Preparation Tasks** — tasks, deadlines, dependencies, state transitions.
- **Budget** — planned vs actual amounts, currencies.
- **Readiness & Recovery** — readiness calculation, dependency-aware blocker detection, feasible recovery actions (DTRR; see `RESEARCH_PLAN.md`).
- **Accountability** — commitments and follow-through measures.
- **AI Assistance** — adapter in Spring Boot for FastAPI; suggestion validation.

These are logical modules inside one Spring Boot application (a modular monolith), not separate services.

## Cross-cutting concerns

- **Security:** see `CLAUDE.md`. Least privilege; per-user data isolation.
- **Observability:** structured logs without personal data; correlation ID across React → Spring → FastAPI (design when needed).
- **Configuration:** environment variables; `.env.example` templates only.
- **Testing:** deterministic logic unit-tested; contract tests for Spring↔FastAPI with the AI side mocked.

## Open decisions

- Build tool (Maven vs Gradle) — Maven is assumed unless the user chooses otherwise.
- JWT storage on the client and refresh strategy.
- Service-to-service authentication between Spring Boot and FastAPI.
- Whether readiness results are persisted or computed on demand.
- Integration-test database strategy (Testcontainers vs local MySQL).
