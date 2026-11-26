"""Environment-driven configuration. No secrets or hostnames are hard-coded."""

from __future__ import annotations

import os
from dataclasses import dataclass, field
from pathlib import Path


DEFAULT_DATA_DIR = Path(__file__).resolve().parents[2] / "data"


def _float(name: str, default: float) -> float:
    raw = os.environ.get(name, "").strip()
    return float(raw) if raw else default


def _int(name: str, default: int) -> int:
    raw = os.environ.get(name, "").strip()
    return int(raw) if raw else default


def _opt(name: str) -> str | None:
    raw = os.environ.get(name, "").strip()
    return raw or None


@dataclass(frozen=True)
class Settings:
    # Secrets are excluded from repr so they never reach logs.
    llm_api_key: str | None = field(default=None, repr=False)
    internal_token: str | None = field(default=None, repr=False)
    llm_base_url: str = "https://api.openai.com/v1"
    llm_model: str | None = None
    embedding_model: str | None = None
    llm_timeout_seconds: float = 15.0
    data_dir: Path = DEFAULT_DATA_DIR
    rag_min_similarity: float = 0.15
    rag_min_term_coverage: float = 0.50
    rag_top_k: int = 4
    shortlist_k: int = 8

    @property
    def use_external_llm(self) -> bool:
        return bool(self.llm_api_key and self.llm_model)

    @property
    def use_external_embeddings(self) -> bool:
        return bool(self.llm_api_key and self.embedding_model)

    @classmethod
    def from_env(cls) -> "Settings":
        return cls(
            llm_api_key=_opt("LLM_API_KEY"),
            internal_token=_opt("AI_SERVICE_INTERNAL_TOKEN"),
            llm_base_url=os.environ.get("LLM_BASE_URL", "").strip() or cls.llm_base_url,
            llm_model=_opt("LLM_MODEL"),
            embedding_model=_opt("EMBEDDING_MODEL"),
            llm_timeout_seconds=_float("LLM_TIMEOUT_SECONDS", 15.0),
            data_dir=Path(os.environ.get("DATA_DIR", "").strip() or DEFAULT_DATA_DIR),
            rag_min_similarity=_float("RAG_MIN_SIMILARITY", 0.15),
            rag_min_term_coverage=_float("RAG_MIN_TERM_COVERAGE", 0.50),
            rag_top_k=_int("RAG_TOP_K", 4),
            shortlist_k=_int("RECOMMEND_SHORTLIST_K", 8),
        )
