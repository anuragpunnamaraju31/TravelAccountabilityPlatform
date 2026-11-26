# IMPLEMENTATION STATUS

Last updated: 2026-11-26

## Current status

**Phase 4 - Dataset, AI service (FastAPI), RAG, Spring AI adapter: implemented in the working tree, awaiting user review (uncommitted).**

Phases 1-3 are committed and pushed to `origin/main` (`72cf191`, `01cf00b`, `0b870aa`). Phase 4 adds `data/` (18 destinations, 6 knowledge documents), the `ai-service/` FastAPI project, and the Spring `integration` package with three AI endpoints. Results: `pytest` in `ai-service/` **29 passed**; `./mvnw test` in `backend/` **118 tests, 0 failures, 1 skipped** (`MySqlSchemaValidationTest`, needs a real MySQL). The AI service was also started with uvicorn and exercised over HTTP (health, token check, RAG, recommend).

**Not verified / limits:**
- V1-V3 have still **never run against MySQL**; Hibernate `ddl-auto=validate` against the entities is unverified. Spring API tests use in-memory repositories.
- The Spring adapter was tested against a fake FastAPI (JDK HTTP server) and the real FastAPI was tested separately; the two **have not been run together end-to-end** (the backend cannot start without MySQL and `JWT_SECRET`).
- **FAISS is not active on this machine**: `faiss-cpu` has no wheel for Python 3.15.2 (`pip index versions faiss-cpu` finds nothing). The service uses the exact NumPy cosine fallback and reports `vector_backend` in `/health`. The FAISS code path (`faiss.IndexFlatIP`) is written but **untested here**.
- The **external OpenAI-compatible LLM/embedding path is untested against a real provider** (no key). It is covered only by stubbed unit tests; all demos and tests run on the offline TF-IDF / rule-based fallback.
- Recommendation weights (interest .30, budget .20, duration .15, season .10, mood .10, semantic .15) and the RAG thresholds (cosine >= 0.15, term coverage >= 0.50) are **unvalidated design choices**. The threshold was set from 13 hand-written questions (answerable >= 0.22, out-of-domain <= 0.10); that is a tiny sample, not a tuned or evaluated result. No accuracy, precision or user-study claims are made.
- Destination and knowledge content is hand-written, qualitative and **not authoritative** (visa, permit, price and season facts must be checked with official sources). Destination `budget_tier` is a qualitative label, not a price.
- Not built: rate limiting on AI endpoints, caching, streaming, conversation memory, frontend, scheduled alerts.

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

## Phase 4 decisions and contract

- **Boundary:** React -> Spring only; Spring -> FastAPI only; FastAPI has no DB access. AI output is advisory: the AI endpoints return JSON and never write to the database (a test compares tasks and budget before and after `explain-readiness`).
- **Spring endpoints** (all authenticated): `POST /api/v1/ai/recommend-destinations`, `POST /api/v1/ai/ask`, `GET /api/v1/trips/{tripId}/ai/explain-readiness`. The last path follows the OBJECTIVE text; the STEP 4 text listed it under `/api/v1/ai`, which was not followed.
- **Failure behaviour:** connect 2s / read 10s timeouts (`AI_CONNECT_TIMEOUT_MS`, `AI_READ_TIMEOUT_MS`). Connection refusal, timeout, 4xx/5xx or an invalid body -> HTTP 503 `AI_SERVICE_UNAVAILABLE`. `explain-readiness` instead returns 200 with `source: DETERMINISTIC_FALLBACK`, built from the Spring-computed report. Responses are shape-validated (<= 3 recommendations, score 0-100, grounded answers must cite sources).
- **Config (env only):** Spring: `AI_SERVICE_URL` (default `http://localhost:8001`), `AI_SERVICE_INTERNAL_TOKEN`. FastAPI: `LLM_API_KEY`, `LLM_BASE_URL`, `LLM_MODEL`, `EMBEDDING_MODEL`, `AI_SERVICE_INTERNAL_TOKEN`, `DATA_DIR`, `RAG_*`. The two internal tokens must match. If the token is unset the check is disabled (local development only). No secrets in the repository; `.env.example` has empty placeholders.
- **Data sent to the AI service:** the user's query/question, stored travel-preference JSON, and a readiness snapshot (scores, task titles, derived reasons, budget shortfall, currency). No e-mail address, name or user id is sent. Task titles are user-entered text and are treated as untrusted by the AI service (schema validation; LLM output length-checked).
- **New Python dependencies:** fastapi, uvicorn, pydantic, httpx, numpy, pytest; `faiss-cpu` is listed for Python < 3.14 only. No LangChain or other orchestration framework. No new Java dependencies (the JDK `HttpServer` is used only in tests).
- **Open:** how FastAPI is started alongside Spring for demos (`uvicorn app.main:create_app --factory --port 8001` works), and whether to evaluate recommendation/RAG quality on a labelled set before any quality claims are made.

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
- [x] Python 3.15.2 runs FastAPI 0.165, Pydantic 2.14, NumPy 2.5 and pytest 9 (verified). **FAISS is not installable on 3.15** (no `faiss-cpu` wheel). To use real FAISS, create the venv with Python 3.10-3.13 and `pip install faiss-cpu`; the service picks it up automatically and logs the backend.
- [x] Repository hosting: GitHub `anuragpunnamaraju31/TravelAccountabilityPlatform`; `main` pushed with `--force-with-lease` pinned to the initial README commit `c46eb6a`, which was replaced.
- [ ] Review and accept the documentation set.

## Next implementation step

After the user accepts this documentation set:

1. Make the initial commit of the documentation (only on the user's instruction).
2. **Phase 1 — Backend skeleton:** scaffold the Spring Boot project in `backend/` (Java 21, Maven assumed), with a health endpoint, profile-based config, and Flyway wired to an initial empty/baseline migration against MySQL. Include one passing test. No authentication, domain features or AI integration yet.

Subsequent phases are proposed, not committed: domain model (trips, tasks, dependencies, budget) → deterministic readiness/blocker logic with tests → frontend skeleton → authentication → AI service skeleton and contract → RAG (FAISS) → evaluation.
