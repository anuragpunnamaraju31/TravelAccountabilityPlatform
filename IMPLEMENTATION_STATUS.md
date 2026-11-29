# IMPLEMENTATION STATUS

Last updated: 2026-11-29 (docs reconciled with HEAD `98d4a92`; tests re-run: 142 JUnit / 37 pytest / 45 Vitest)

## Current status

Phases 1-6 are committed on `main` and pushed to `origin/main` (latest `98d4a92`). Counts below marked "at the time" are historical; current counts at HEAD: `./mvnw test` **142 tests, 0 failures, 1 skipped**; `pytest` **37 passed**; `vitest` **45 passed**. **Deployment (reported by the maintainer on 2026-11-29; not independently verified by Claude or by an automated test):** the three-container Docker Compose stack (MySQL 8.4, Spring Boot backend, FastAPI AI service) was built and came up healthy, and the app is live over HTTPS via Cloudflare Pages (`https://travel-accountability-platform.pages.dev`) and a Cloudflare Tunnel for the API. Not recorded: health-check output, tunnel hostname, or a post-deploy test run; these are to be determined.

**Phase 6 - Indian-standard defaults, starter timeline, verifiable completion, departure gate, landing page and maps: implemented and committed (`c941e27`; hardening in `98d4a92`).**

What changed:
- `V4__task_verification_and_indian_defaults.sql` (V1-V3 untouched): `tasks.verification_reference`, `tasks.verified_at`, `trips.destination_lat`, `trips.destination_lng`; entities updated.
- INR is the default currency; `BudgetRateCard.defaults()` is an INR rate card (documented, rounded planning assumptions, **not** sourced prices); the original unit-less card is kept as `BudgetRateCard.notional()` for arithmetic tests. Production recovery uses `RecoveryParameters.inr()` (minimum expedite fee 500); the benchmark and planner unit tests keep `defaults()` so the 60-scenario results are unchanged. The calculator ignores the currency code: choosing a non-INR currency applies the INR numbers unconverted (the wizard warns).
- `StarterTaskTimelineGenerator` creates a 5-task dependency diamond on trip creation (default on; `autoGenerateTasks:false` disables), tailored to travel mode, accommodation tier and a permit keyword heuristic; deadlines are computed backwards from departure and clamped to today.
- Verifiable completion: completing a mandatory HIGH/CRITICAL task requires `verificationReference` (400 `VERIFICATION_REFERENCE_REQUIRED`); `verifiedAt` is stamped; reopening clears the proof. Prerequisite check (409) is evaluated before the proof check.
- Departure gate: moving a trip to `READY` or `IN_PROGRESS` returns 409 `DEPARTURE_GATE_BLOCKED` with `details.blockingTasks`/`blockingTaskTitles` while any mandatory task is unfinished, blocked, overdue, or completed without required proof. New status `IN_PROGRESS`; a started trip can only be completed or cancelled. A trip with zero mandatory tasks passes the gate.
- Data: `data/destinations/destinations.json` is now 18 Indian destinations (the 6 international ones were removed; 6 Indian ones added) with `state`, `nearest_hub`, `latitude`, `longitude`, `image_url`; new knowledge document `07-india-domestic-travel-essentials.md`; the IRCTC window in document 05 was corrected to the current ~60 days. FastAPI and Spring pass state, coordinates, image, hub, budget tier and ideal duration through to React.
- Frontend: public landing page at `/` (authenticated users go to `/dashboard`), `formatINR` (Indian grouping), `DestinationImage` with gradient fallback, Leaflet/OpenStreetMap `DestinationMap` (wizard Path B pins, Path A click-to-pin, workspace pin), quick-pick destination chips, proof dialog and "Verified (Ref: ...)" badge, "Start Trip" button with gate blocker list and "Trip Active - Bon Voyage!" state. `leaflet` and `@types/leaflet` were added (justified: requested; OSM tiles, no API key). The two map pages are lazy-loaded.

Regional recommender: queries naming South/North(Himalayas)/West/East-Northeast India restrict the pool to that macro-region's catalogue states (keyword matching; applies only when >=3 destinations match). `pytest` is now **37 passed**.

Results (at the time of Phase 6; superseded by the HEAD counts above): `./mvnw test` 135 tests, 0 failures, 1 skipped (MySQL-only test); `pytest` in `ai-service/` 37 passed; frontend `tsc`, `eslint`, `npm run build` clean and `vitest` **45 passed**. A live FastAPI smoke test (real HTTP on :8001) passed: health, `/ai/recommend` (coordinates, state, hub, budget tier and duration present for all three results; each returned image URL resolved to `image/jpeg`), and `/ai/rag/ask` (grounded IRCTC/Tatkal answer citing document 07, a permit question, and an out-of-domain refusal).

Phase 6 not verified / limits:
- **Verified against live MySQL (2026-11-27):** the backend was started against a real MySQL with `spring.flyway.enabled=true` and `spring.jpa.hibernate.ddl-auto=validate` (Flyway V1-V4 applied, Hibernate `validate` passed on all entities, as reported by the maintainer who ran the stack). A scripted live run through the real stack (MySQL + Spring Boot :8080 + FastAPI :8001 + Vite :5173) passed **48/48 HTTP checks**: health, register/login/`users/me`, Top-3 recommendation, trip creation with 5 starter tasks and INR budget, `DEPENDENCY_CYCLE`, `DEPARTURE_GATE_BLOCKED`, `VERIFICATION_REFERENCE_REQUIRED`, completion with proof and `verifiedAt`, Start Trip, grounded and refused RAG, cross-user 404s, frontend reachability. Not covered: the `MySqlSchemaValidationTest` is still skipped in `./mvnw test` (the live run is the evidence, not an automated test), and the browser UI was not exercised (only HTTP reachability and jsdom tests).
- Image URLs are hot-linked from Wikimedia Commons (`Special:FilePath`); they resolved when checked on 2026-11-27 but are third-party and licences vary per file (credit is stored per destination). The UI falls back to a gradient card if an image fails. Coordinates come from Wikipedia except Rann of Kutch (Dhordo, 23.83N 69.68E), which was entered from general knowledge and is approximate. Destination text, permit notes (they say rules differ for Indian citizens and foreign nationals and must be checked officially) and the "typical" budget tiers are hand-written and not authoritative.
- The INR rate card, starter-task offsets/lead times and the permit keyword list are unvalidated heuristics. The frontend keeps a generated copy of the destination catalogue (`frontend/src/data/destinations.ts`) for the landing page, photos and quick-pick; it can drift from the dataset if one is edited without regenerating.
- The map needs internet access for OpenStreetMap tiles (pins and popups still work offline over a blank background). OSM's tile usage policy applies; heavy traffic would need a different tile provider.
- Interactive behaviour (Leaflet click-to-pin, the real tile layer, responsive layout) has only been checked in jsdom, not in a browser.
- Hardening (2026-11-27): `react-router-dom` upgraded 6.30 -> 7.18.7; `npm audit` reports 0 vulnerabilities and tsc, eslint, vitest (45) and build pass (not exercised in a browser). `/api/v1/auth/**` has an in-memory sliding-window rate limiter (20 requests/minute per client IP, 429 `RATE_LIMITED`, `Retry-After` header; `SlidingWindowRateLimiterTest`, `AuthRateLimitTest`). Limits: per-instance memory only, resets on restart, and the client IP is the socket address unless `RATE_LIMIT_CLIENT_IP_HEADER` is set (needed behind Cloudflare Tunnel). The backend suite is now 142 tests, 1 skipped.

**Phase 5 - Frontend (React/TypeScript/Vite), 60-scenario DTRR benchmark, Docker/Cloudflare packaging: implemented and committed (`c941e27`, together with Phase 6).**

Phase 5 adds:
- `frontend/`: login/register (demo quick-fill only in dev or with `VITE_ENABLE_DEMO=true`), dashboard, trip wizard (Path A known destination / Path B natural-language recommendations with per-dimension score bars and a live four-tier budget preview), trip workspace with four tabs (Accountability & DTRR, Task Plan with cycle-path display, Budget, Knowledge/Alerts/Feedback), profile. The frontend calls only Spring Boot `/api/v1/**` through one Axios client with a JWT interceptor and computes no readiness, cycle or budget values.
- Backend: stateless `POST /api/v1/budget/preview` (reuses `BudgetCalculator`) so the wizard can show tier estimates before a trip exists.
- `EvaluationBenchmarkRunner` expanded to 60 synthetic scenarios (4 classes x 15) and B1/B2/DTRR comparison; writes `target/dtrr-benchmark-results.csv` and `target/dtrr-benchmark-summary.csv`.
- `backend/Dockerfile`, `ai-service/Dockerfile`, `frontend/Dockerfile`, root `docker-compose.yml`, `.env.example`, `docs/DEPLOYMENT.md`.

Results (at the time of Phase 5; historical): `./mvnw test` in `backend/` 121 tests, 0 failures, 1 skipped (`MySqlSchemaValidationTest`, needs MySQL). `frontend/`: `tsc --noEmit`, `eslint`, `npm run build` clean; `vitest` 23 passed (API client interceptor, ProtectedRoute, wizard, task/cycle display, recovery confirm flow, RAG refusal, feedback gating). The Phase 4 `pytest` result (29 passed) is unchanged; the AI service was not modified.

**Phase 5 not verified / limits:**
- *(Superseded 2026-11-29: the maintainer reports the Compose stack was built and healthy and Pages/Tunnel deployed; see Current status.)* At Phase 5 time the Docker images and `docker-compose.yml` had never been built or run.
- The frontend unit tests use mocked API modules; the live HTTP run (Phase 6) reached the Vite server but the UI has **not been exercised in a real browser**, and there are no browser end-to-end tests.
- *(Resolved: `react-router-dom` was upgraded to 7.18.7 and `npm audit` reports 0 vulnerabilities; see Phase 6 hardening.)* Originally `npm audit` reported 2 moderate advisories in react-router 6.x.
- **Benchmark caveats (important for any paper):** the 60 scenarios are synthetic, generated from seeded random parameters, and ground truth is assigned *by construction* by the same author who wrote DTRR. DTRR's perfect trip-level precision/recall/F1 (1.0) is therefore expected and is **not independent validation**; B2 (deadline-only) is silent by design. Classes are imbalanced (45 at-risk vs 15 normal), DTRR parameters are unfitted, and latency is a single-machine JIT-warmed average, indicative only. Recovery feasibility is the share of at-risk scenarios with at least one feasible, independently re-validated action (DTRR 97.8%).
- Frontend dependency versions: TypeScript is pinned to `~5.9` because typescript-eslint does not yet support TS 7. Tailwind v4, Vitest, Testing Library, ESLint are dev tooling; no UI kit or state library was added.

**Phase 4 not verified / limits:**
- *(Superseded: Flyway V1-V4 and Hibernate `validate` were later verified against live MySQL; see Phase 6.)* Spring API tests use in-memory repositories.
- The Spring adapter was tested against a fake FastAPI (JDK HTTP server) and the real FastAPI was tested separately; the two **have not been run together end-to-end** (the backend cannot start without MySQL and `JWT_SECRET`).
- **FAISS is not active on this machine**: `faiss-cpu` has no wheel for Python 3.15.2 (`pip index versions faiss-cpu` finds nothing). The service uses the exact NumPy cosine fallback and reports `vector_backend` in `/health`. The FAISS code path (`faiss.IndexFlatIP`) is written but **untested here**.
- The **external OpenAI-compatible LLM/embedding path is untested against a real provider** (no key). It is covered only by stubbed unit tests; all demos and tests run on the offline TF-IDF / rule-based fallback.
- Recommendation weights (interest .30, budget .20, duration .15, season .10, mood .10, semantic .15) and the RAG thresholds (cosine >= 0.15, term coverage >= 0.50) are **unvalidated design choices**. The threshold was set from 13 hand-written questions (answerable >= 0.22, out-of-domain <= 0.10); that is a tiny sample, not a tuned or evaluated result. No accuracy, precision or user-study claims are made.
- Destination and knowledge content is hand-written, qualitative and **not authoritative** (visa, permit, price and season facts must be checked with official sources). Destination `budget_tier` is a qualitative label, not a price.
- Not built: rate limiting on AI endpoints, caching, streaming, conversation memory, scheduled alerts.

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
