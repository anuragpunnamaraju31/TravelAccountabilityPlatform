# CLAUDE.md — Engineering Instructions

Permanent instructions for working on the **Travel Accountability Platform**, a final-year project. Read this file, `ARCHITECTURE.md` and `IMPLEMENTATION_STATUS.md` before making changes. If a request conflicts with this file, say so and ask before proceeding.

## Product objective

Help travellers turn an intention to travel into a feasible plan, track preparation, detect critical blockers and identify practical recovery actions before departure.

## Approved architecture

| Concern | Choice |
|---|---|
| Frontend | React, TypeScript, Vite |
| Main backend | Java 21, Spring Boot |
| Database | MySQL, schema managed by Flyway migrations |
| AI service | Python, FastAPI |
| Semantic retrieval | FAISS — introduced **only** when the RAG feature is implemented |
| Authentication | Spring Security + JWT, in the appropriate phase (not before) |
| Repository | Single monorepo |

Planned top-level layout (create directories only when their phase begins): `frontend/`, `backend/`, `ai-service/`, `docs/`.

### Authority and data flow

- Spring Boot is the authoritative application backend and the system of record.
- React calls Spring Boot only. React never calls FastAPI or MySQL directly.
- Spring Boot calls FastAPI when AI processing is needed.
- FastAPI never writes to MySQL and holds no authoritative state.
- MySQL is authoritative for transactional data.

## Deterministic-logic rule (non-negotiable)

The following MUST be computed by deterministic, testable business logic in Spring Boot:

- budget calculations
- task deadlines
- task dependencies
- task state
- accountability calculations
- readiness scores and blocker detection

AI MUST NOT autonomously change financial values or authoritative task state. AI output is a *suggestion*: it is returned to Spring Boot, validated, presented to the user, and applied only through the normal deterministic path after explicit user confirmation. AI failures or timeouts must degrade gracefully; core features must work with the AI service down.

## Engineering constraints

- Build only what the current phase requires. Do not scaffold future phases early.
- Prefer simple, readable code over clever abstractions. Match the style of surrounding code.
- Layered backend: controller → service → repository. Business rules live in services/domain classes, not controllers or entities' persistence glue.
- DTOs at API boundaries; do not expose JPA entities.
- Schema changes only via new Flyway migrations. Never edit an applied migration.
- Use `BigDecimal` for money, with an explicit currency; never floating point.
- Store timestamps in UTC; handle time zones at the edges.
- Validate all input at the API boundary; return consistent error responses.
- TypeScript `strict` mode on; no `any` without a justifying comment.
- Python: type hints, Pydantic models for all request/response schemas.
- Configuration via environment variables / profile files; no hard-coded hostnames, credentials or ports in code.

## Rules against unnecessary technologies

Do not add any of the following without an explicit, documented decision from the user: microservices beyond the two approved services, message brokers (Kafka, RabbitMQ), Redis or other caches, GraphQL, Kubernetes, additional databases (MongoDB, Postgres, a separate vector DB), ORMs/frameworks that duplicate approved ones, state-management libraries before a demonstrated need, or any LLM orchestration framework (e.g. LangChain) by default. Every new dependency must be justified in the PR/commit description. FAISS is not added until RAG work starts.

## Testing expectations

- Deterministic business logic (budget, deadlines, dependencies, readiness, blockers, accountability) requires unit tests including edge cases (cycles in dependencies, past deadlines, zero/negative budget, currency mismatch).
- Backend: JUnit 5 for unit tests; integration tests against a real MySQL (e.g. Testcontainers) for repositories and Flyway migrations — decide and record when the backend is scaffolded.
- Frontend: component and behaviour tests for non-trivial UI; type-check and lint must pass.
- AI service: pytest; the Spring↔FastAPI contract must be tested with the AI side mocked.
- Never claim something works without having run it. Report failing tests verbatim; do not weaken or delete tests to make them pass.

## Security requirements

- No secrets in the repository: no passwords, JWT signing keys, API keys, or `.env` files. Commit only `*.example` templates with placeholder values.
- Passwords hashed with BCrypt (or stronger); never logged or returned.
- JWT: short-lived access tokens, signing key from environment, validated on every request; authorization checks on every resource (users access only their own trips/tasks).
- Parameterised queries only (JPA/prepared statements); no string-built SQL.
- Configure CORS to explicit origins; no wildcard in non-dev profiles.
- Treat user content sent to the AI service as untrusted (prompt injection): AI output is validated and never executed or trusted as authoritative.
- Minimise personal data (passport, payment, ID numbers must not be stored unless a requirement is approved). Do not log personal data.
- Keep dependencies current and avoid abandoned packages.

## Git discipline

- Default branch `main`. Work on short-lived branches (`feature/…`, `fix/…`, `docs/…`).
- Small, focused commits with imperative messages explaining *why*.
- **Do not commit, push, create remotes or GitHub repositories unless the user explicitly asks.** The user reviews and accepts work first.
- Never commit generated output, dependencies, secrets or local databases (see `.gitignore`).
- Never rewrite published history or force-push without explicit approval.

## Documentation honesty

- Keep `IMPLEMENTATION_STATUS.md` accurate in the same change that alters status. Never mark unimplemented work as complete.
- Never invent experimental results, metrics, citations or benchmark numbers. Mark unknowns as "to be determined".
- DTRR (see `RESEARCH_PLAN.md`) is a *proposed* research direction, not an established novelty claim; do not describe it as novel until the literature review supports that.

## Working agreement

- Work phase by phase; stop and wait for user review at the end of each phase.
- Before implementing, state the plan and assumptions briefly. Ask about decisions that are genuinely the user's.
