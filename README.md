# Travel Accountability Platform

A final-year project that helps travellers turn an intention to travel into a feasible plan, track preparation, detect critical blockers and identify practical recovery actions before departure.

> **Status: Phases 1-6 implemented and committed.** Backend, AI service and frontend exist; the three-container Docker Compose stack (MySQL 8.4, Spring Boot backend, FastAPI AI service) was built and reported healthy, and the app is deployed over HTTPS via Cloudflare Pages (<https://travel-accountability-platform.pages.dev>) and a Cloudflare Tunnel (both reported by the maintainer, not re-verified in an automated test). Flyway V1-V4 and Hibernate validation were verified against a live MySQL (48/48 live E2E HTTP checks). Automated tests at HEAD: 142 JUnit (1 skipped), 37 pytest, 45 Vitest. See [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).

## Architecture

| Component | Technology |
|---|---|
| Frontend | React, TypeScript, Vite |
| Backend (system of record) | Java 21, Spring Boot |
| Database | MySQL + Flyway migrations |
| AI service | Python, FastAPI |
| Semantic retrieval | FAISS (NumPy fallback where no wheel exists) |
| Authentication | Spring Security + JWT |

React calls Spring Boot; Spring Boot calls FastAPI when AI processing is needed. Budget, deadline, dependency, task-state and accountability logic is deterministic; AI only suggests. Details: [ARCHITECTURE.md](ARCHITECTURE.md).

## Research direction

The project investigates a proposed approach, *Dependency-Aware Trip Readiness and Recovery (DTRR)*. This is a proposal, not an established novelty claim. See [RESEARCH_PLAN.md](RESEARCH_PLAN.md).

## Setup

Prerequisites: JDK 21, Node.js 22+, Python 3.12+ (for FAISS wheels), MySQL 8.x or Docker.

Copy `.env.example` to `.env` and fill in the placeholders (never commit `.env`).

| Component | Run | Test |
|---|---|---|
| Backend (`backend/`, :8080) | set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, then `./mvnw spring-boot:run` | `./mvnw test` (no MySQL needed; one test skipped) |
| AI service (`ai-service/`, :8001) | `python -m uvicorn app.main:create_app --factory --port 8001` (see its README) | `pytest` |
| Frontend (`frontend/`, :5173) | `npm install && npm run dev` (`VITE_API_BASE_URL`, default `http://localhost:8080`) | `npm test`, `npm run build` |
| Full stack | `docker compose up --build` (add `--profile tunnel` for Cloudflare Tunnel) | - |

Deployment (Docker Compose, Cloudflare Pages, Cloudflare Tunnel): [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

## Indian-standard defaults

Trips default to INR with an INR planning rate card (rounded assumptions, not live prices). Creating a trip generates a dependency-linked starter checklist (ID/permit check, main booking, stay, insurance, packing). High-priority mandatory tasks need a booking reference or PNR to be marked complete, and a trip can only move to READY / IN_PROGRESS ("Start Trip") once every mandatory task is completed and verified. The public landing page is at `/`; maps use OpenStreetMap through Leaflet (no API key).

## DTRR benchmark

`./mvnw test` runs a 60-scenario synthetic benchmark (B1 checklist vs B2 deadline-only vs DTRR) and writes `backend/target/dtrr-benchmark-results.csv` and `dtrr-benchmark-summary.csv`. Scenarios and ground truth are synthetic and constructed by the author, so the results are a sanity check, not independent evidence. See the caveats in [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).

## Project documents

- [CLAUDE.md](CLAUDE.md) — engineering rules and constraints
- [ARCHITECTURE.md](ARCHITECTURE.md) — components, API flow, data ownership
- [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) — current status and next step
- [RESEARCH_PLAN.md](RESEARCH_PLAN.md) — research problem, evaluation plan, limitations
