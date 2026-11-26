"""FastAPI entry point. Holds no authoritative state and never touches MySQL.

Run with: uvicorn app.main:create_app --factory --port 8001
"""

from __future__ import annotations

import hmac
import logging

from fastapi import Depends, FastAPI, Header, HTTPException

from app.config import Settings
from app.models.schemas import (
    AskRequest, AskResponse, ExplainReadinessRequest, ExplainReadinessResponse, ExtractContextRequest,
    ExtractContextResponse, RecommendRequest, RecommendResponse,
)
from app.providers.base import EmbeddingProvider, LLMProvider
from app.providers.embedding_provider import LocalTfidfEmbeddingProvider
from app.providers.factory import build_embedder, build_llm
from app.services import readiness_explainer
from app.services.context_extractor import extract_context
from app.services.rag_service import RagService
from app.services.recommender import Recommender
from app.vectorstore.faiss_store import KnowledgeIndex

logging.basicConfig(level=logging.INFO)
log = logging.getLogger("ai-service")


def create_app(settings: Settings | None = None, llm: LLMProvider | None = None,
               embedder: EmbeddingProvider | None = None) -> FastAPI:
    """App factory. Providers can be injected (tests); otherwise they come from the environment."""
    settings = settings or Settings.from_env()
    llm = llm or build_llm(settings)
    embedder = embedder or build_embedder(settings)
    index = KnowledgeIndex.build(settings.data_dir, embedder, LocalTfidfEmbeddingProvider())
    recommender = Recommender(index, llm, settings)
    rag = RagService(index, llm, settings)
    log.info("AI service ready: llm=%s embeddings=%s vector_backend=%s internal_token=%s",
             llm.name, index.embedder_name, index.backend, "required" if settings.internal_token else "disabled")

    def require_token(x_internal_token: str | None = Header(default=None)) -> None:
        expected = settings.internal_token
        if expected and not hmac.compare_digest(x_internal_token or "", expected):
            raise HTTPException(status_code=401, detail="invalid internal token")

    app = FastAPI(title="Travel Accountability AI Service", version="0.1.0")
    guarded = [Depends(require_token)]

    @app.get("/health")
    def health() -> dict[str, object]:
        return {"status": "ok", "llm": llm.name, "embeddings": index.embedder_name,
                "vector_backend": index.backend, "chunks": len(index.chunks),
                "destinations": len(index.destinations)}

    @app.post("/ai/extract-context", response_model=ExtractContextResponse, dependencies=guarded)
    def extract(req: ExtractContextRequest) -> ExtractContextResponse:
        return ExtractContextResponse(context=extract_context(req.text, llm))

    @app.post("/ai/recommend", response_model=RecommendResponse, dependencies=guarded)
    def recommend(req: RecommendRequest) -> RecommendResponse:
        return recommender.recommend(req.query, req.context, req.preferences)

    @app.post("/ai/rag/ask", response_model=AskResponse, dependencies=guarded)
    def ask(req: AskRequest) -> AskResponse:
        return rag.ask(req.question)

    @app.post("/ai/explain-readiness", response_model=ExplainReadinessResponse, dependencies=guarded)
    def explain(req: ExplainReadinessRequest) -> ExplainReadinessResponse:
        return readiness_explainer.explain(req, llm)

    return app
