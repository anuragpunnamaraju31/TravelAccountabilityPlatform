# IMPLEMENTATION STATUS

Last updated: 2026-11-26

## Current status

**Phase 3 — Security, REST API, notifications, feedback: implemented in the working tree, awaiting user review (uncommitted).**

Phases 1 and 2 are committed (`72cf191`, `01cf00b`). Phase 3 adds `V3__security_notifications_feedback.sql`, Spring Security with stateless JWT, and REST controllers/DTOs/services for user, preference, trip, budget, task, accountability, notification and feedback, plus a global `@RestControllerAdvice` error envelope. `./mvnw test`: 99 tests, 0 failures, 1 skipped (`MySqlSchemaValidationTest`, needs a real MySQL). **Not yet verified:** that V1-V3 run on MySQL and that Hibernate `ddl-auto=validate` accepts every entity (including the new `Notification`, `TripFeedback` and `Trip.currencyCode`); the API tests replace JPA with in-memory repositories (test code only), so SQL, mappings, constraints and cascades were not exercised. No frontend, no AI service.

| Area | Status |
|---|---|
| Repository / Git | `main`; documentation committed in `c39ff7f`; `backend/` committed as the Phase 1 checkpoint |
| Documentation (CLAUDE.md, ARCHITECTURE.md, RESEARCH_PLAN.md, README.md) | Committed |
| Frontend | Not started |
| Backend | Phase 2 engines plus Phase 3 REST API under `/api/v1` (auth, users/me, trips, budget, tasks and dependencies, accountability readiness/recovery/apply, notifications, feedback). Ownership enforced by `TripAccessService` (other users' resources return 404) |
| Database / Flyway | `V1`, `V2` and `V3__security_notifications_feedback.sql` written; **none verified against a real MySQL server** (a MySQL service exists locally but no credentials were available). Run `MySqlSchemaValidationTest` with `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` set to a throwaway schema |
| AI service | Not started |
| Authentication | Implemented: BCrypt passwords, HS256 JWT (`JWT_SECRET` required, >= 32 bytes, no default; startup fails without it), explicit CORS origins. No refresh tokens, logout/revocation, rate limiting or account lockout yet |
| RAG / FAISS | Not started (deferred by design) |
| Research (DTRR) | Plan drafted; literature review not started. Prototype implemented and compared with two baselines on **4 hand-made synthetic scenarios** (`EvaluationBenchmarkRunner`, output `backend/target/dtrr-benchmark-results.csv`). Illustrative only: ground truth is author-assigned, parameters are unfitted design choices, and nothing here supports a novelty or accuracy claim |

## Phase 2 known limits and open decisions

- **Currency:** the specified schema has no currency column, so the engines take a currency code as input and assume one currency per trip. A `currency` column on `trips` needs a decision (new migration).
- **Budget rate card:** `BudgetRateCard.defaults()` holds placeholder rates, not real prices (to be determined).
- **DTRR parameters** (weights, caps, float thresholds) and **recovery parameters** (expedite = 50% lead reduction at 50% cost, 50.00 minimum fee) are initial choices, not fitted.
- Schedule model: tasks in progress get no lead-time credit; independent tasks assumed parallel; a recovery action is judged alone against the reserve, not as a combined plan.
- BLOCKED takes precedence over OVERDUE in effective status; SKIPPED and optional prerequisites never block.
- Extra enums beyond those specified: `TravelMode`, `AccommodationTier`, `TripStatus` (columns remain VARCHAR; `task_type` stays a free string).

## Phase 3 known limits and decisions

- **Config (environment only):** `JWT_SECRET` (required), `JWT_EXPIRATION_MINUTES` (default 60), `CORS_ALLOWED_ORIGINS` (default `http://localhost:5173`; wildcards rejected), `NOTIFICATION_EMAIL_FROM` and `SPRING_MAIL_*` (optional). The only JWT secret in the repository is the test-only constant in `ApiTestBase`.
- **Dependencies added** (justified): `spring-boot-starter-security`, `jjwt-*` 0.12.6 (JWT, as specified), `spring-boot-starter-mail` (optional SMTP delivery; inert unless `spring.mail.host` is set), `spring-boot-starter-security-test`.
- **Isolation:** another user's trip/task/dependency/budget item is reported as 404, never 403, so existence is not revealed.
- **Server-enforced task rules:** BLOCKED/OVERDUE cannot be set; a task cannot be COMPLETED while a mandatory prerequisite is open (409); only optional tasks can be SKIPPED.
- **Recovery apply:** requires `confirmed=true`; the server recomputes the plan and applies only an action the planner currently judges feasible. EXPEDITE shortens lead time and moves the surcharge from the reserve into the task cost; REALLOCATE lowers the planned reserve; DROP skips an optional task; RESCHEDULE moves a deadline.
- **Notifications:** one summary e-mail per dispatch; without SMTP configuration it is recorded with status LOGGED and logged without recipient or content.
- **Feedback** is accepted once per trip and only when the trip is COMPLETED (design choice).
- **Currency:** `trips.currency_code` (default `USD` from the migration; set explicitly by the API). The budget rate card is still a placeholder in a notional currency, so generated budgets are not real prices in any currency.
- **Test strategy:** no Testcontainers/Docker or H2 is available or approved, so API tests use test-only in-memory repositories; real-database verification relies on the opt-in `MySqlSchemaValidationTest`. A decision on Testcontainers vs. a CI MySQL service is still open.
- Not built: refresh tokens, password reset, e-mail verification, account lockout/rate limiting, pagination, OpenAPI docs, scheduled (non-manual) alert dispatch.

## Verified environment

Checked on 2026-10-29 by running version commands in the project shell (Windows 11):

| Tool | Result |
|---|---|
| Java | OpenJDK 21.0.13 (LTS) — meets Java 21 requirement |
| Node.js | v26.13.0 |
| npm | 11.20.0 |
| Python | 3.15.2 |
| Git | 2.56.0.windows.4 |
| Maven | **Not found on PATH** |
| MySQL client (`mysql`) | **Not found on PATH** (a server may still be installed elsewhere; not verified) |

## Outstanding setup work

- [ ] Decide build tool; install Maven (or use Maven wrapper generated by Spring Initializr / Gradle wrapper).
- [ ] Install/verify a MySQL server (version to be chosen; MySQL 8.x assumed) and create a dev database and least-privilege user. Not yet verified.
- [ ] Confirm Node.js v26 is acceptable for Vite/React tooling; consider an LTS release if compatibility problems appear.
- [ ] Confirm Python 3.15 is supported by FastAPI, Pydantic and (later) FAISS wheels; FAISS availability on this Python/Windows combination is **unverified**. Consider a more established Python version if not.
- [ ] Decide repository hosting (GitHub) — not created.
- [ ] Review and accept the documentation set.

## Next implementation step

After the user accepts this documentation set:

1. Make the initial commit of the documentation (only on the user's instruction).
2. **Phase 1 — Backend skeleton:** scaffold the Spring Boot project in `backend/` (Java 21, Maven assumed), with a health endpoint, profile-based config, and Flyway wired to an initial empty/baseline migration against MySQL. Include one passing test. No authentication, domain features or AI integration yet.

Subsequent phases are proposed, not committed: domain model (trips, tasks, dependencies, budget) → deterministic readiness/blocker logic with tests → frontend skeleton → authentication → AI service skeleton and contract → RAG (FAISS) → evaluation.
