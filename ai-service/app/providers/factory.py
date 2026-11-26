"""Chooses external or local providers from configuration."""

from __future__ import annotations

from app.config import Settings
from app.providers.base import EmbeddingProvider, LLMProvider
from app.providers.embedding_provider import LocalTfidfEmbeddingProvider, OpenAICompatibleEmbeddingProvider
from app.providers.llm_provider import LocalRuleBasedLLMProvider, OpenAICompatibleLLMProvider


def build_llm(settings: Settings) -> LLMProvider:
    if settings.use_external_llm:
        assert settings.llm_api_key and settings.llm_model
        return OpenAICompatibleLLMProvider(settings.llm_api_key, settings.llm_base_url,
                                           settings.llm_model, settings.llm_timeout_seconds)
    return LocalRuleBasedLLMProvider()


def build_embedder(settings: Settings) -> EmbeddingProvider:
    if settings.use_external_embeddings:
        assert settings.llm_api_key and settings.embedding_model
        return OpenAICompatibleEmbeddingProvider(settings.llm_api_key, settings.llm_base_url,
                                                 settings.embedding_model, settings.llm_timeout_seconds)
    return LocalTfidfEmbeddingProvider()
