# Travel Accountability Platform

A final-year project that helps travellers turn an intention to travel into a feasible plan, track preparation, detect critical blockers and identify practical recovery actions before departure.

> **Status: early planning.** Only documentation exists. No application code has been written yet. See [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).

## Planned architecture

| Component | Technology |
|---|---|
| Frontend | React, TypeScript, Vite |
| Backend (system of record) | Java 21, Spring Boot |
| Database | MySQL + Flyway migrations |
| AI service | Python, FastAPI |
| Semantic retrieval (later) | FAISS |
| Authentication (later) | Spring Security + JWT |

React calls Spring Boot; Spring Boot calls FastAPI when AI processing is needed. Budget, deadline, dependency, task-state and accountability logic is deterministic; AI only suggests. Details: [ARCHITECTURE.md](ARCHITECTURE.md).

## Research direction

The project investigates a proposed approach, *Dependency-Aware Trip Readiness and Recovery (DTRR)*. This is a proposal, not an established novelty claim. See [RESEARCH_PLAN.md](RESEARCH_PLAN.md).

## Planned setup

Prerequisites (versions to be confirmed as the project is built):

- JDK 21 and Maven (or wrapper)
- Node.js and npm
- Python 3 with `venv`
- MySQL 8.x

Intended layout (not yet created): `frontend/`, `backend/`, `ai-service/`, `docs/`.

Run instructions will be added to this README as each component is implemented. Secrets and `.env` files are never committed; use the provided `*.example` templates once they exist.

## Project documents

- [CLAUDE.md](CLAUDE.md) — engineering rules and constraints
- [ARCHITECTURE.md](ARCHITECTURE.md) — components, API flow, data ownership
- [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) — current status and next step
- [RESEARCH_PLAN.md](RESEARCH_PLAN.md) — research problem, evaluation plan, limitations
