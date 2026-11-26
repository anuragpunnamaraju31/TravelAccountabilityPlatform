# AI service (FastAPI)

Advisory AI features for the Travel Accountability Platform. **Spring Boot is the only caller**; this
service has no database access and holds no authoritative state. Its output is a suggestion that
Spring validates and presents; nothing here changes budgets, tasks or deadlines.

| Endpoint | Purpose |
|---|---|
| `GET /health` | status, active providers, vector backend, corpus size (never requires a token) |
| `POST /ai/extract-context` | natural language -> strict `TravelContext` (rules; LLM only if configured and schema-valid) |
| `POST /ai/recommend` | two-stage hybrid recommender, Top-3 with per-dimension scores |
| `POST /ai/rag/ask` | answers only from `data/knowledge/` + destination attributes, else refuses |
| `POST /ai/explain-readiness` | narrates a readiness report Spring already computed |

## Run

```powershell
python --version                      # 3.15.2 was used; see the FAISS note below
python -m venv .venv
.venv\Scripts\python -m pip install -r requirements.txt
$env:AI_SERVICE_INTERNAL_TOKEN = "<same value as the Spring app>"   # optional locally
.venv\Scripts\python -m uvicorn app.main:create_app --factory --port 8001
.venv\Scripts\python -m pytest            # offline, no API key needed
```

Every setting is an environment variable (see `.env.example`; there is no `.env` loader, set them in
your shell). With no `LLM_API_KEY` the service is fully offline and deterministic.

## Providers

`app/providers/base.py` defines `LLMProvider` and `EmbeddingProvider`.

* **External:** used when `LLM_API_KEY` **and** `LLM_MODEL` (chat) / `EMBEDDING_MODEL` (embeddings) are set;
  any OpenAI-compatible `LLM_BASE_URL`. The key is only sent in the `Authorization` header and is excluded
  from `repr`/logs. If a call fails the service falls back to the local behaviour. *Untested against a real
  provider so far.*
* **Local fallback:** hashed TF-IDF vectors (crc32, so stable across processes) and rule-based / extractive
  logic. Used by all tests.

External embeddings have a different similarity scale than TF-IDF; if you enable them, re-check
`RAG_MIN_SIMILARITY`.

## FAISS

`app/vectorstore/faiss_store.py` uses `faiss.IndexFlatIP` over normalised vectors when `faiss` imports,
otherwise an exact NumPy cosine search. `/health` and the startup log say which is active. On Python 3.15
no `faiss-cpu` wheel exists, so NumPy is used; use Python 3.10-3.13 to get FAISS (not yet tested here).

## How it decides

* **Recommender:** stage 1 scores all destinations on interest/style overlap, budget compatibility,
  duration fit, season fit and energy/crowd match, keeping a shortlist (`RECOMMEND_SHORTLIST_K`); stage 2 adds
  semantic similarity (query vs destination text) and returns the Top-3. Only dimensions the traveller
  actually specified are applied, with weights renormalised to 1, so `score == sum(factor.contribution)`.
* **RAG:** retrieves top-k chunks, requires cosine >= `RAG_MIN_SIMILARITY` and enough question-term coverage
  (`RAG_MIN_TERM_COVERAGE`), otherwise returns a fixed refusal. Locally the answer is extractive (quoted
  sentences with sources); with an LLM the prompt allows only the retrieved context and `INSUFFICIENT_CONTEXT`
  becomes a refusal.
* Weights and thresholds are unvalidated design choices, and the data in `../data` is hand-written and not
  authoritative.

## Security

* Optional `X-Internal-Token` (constant-time comparison) on all `/ai/*` endpoints.
* All inputs are strict Pydantic v2 models (`extra="forbid"`, length limits). User text is treated as
  untrusted; LLM output must validate against the schemas or it is discarded.
