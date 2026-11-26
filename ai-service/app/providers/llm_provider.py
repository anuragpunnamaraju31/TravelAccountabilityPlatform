"""LLM providers: an OpenAI-compatible HTTP client and a deterministic offline fallback."""

from __future__ import annotations

import logging

import httpx

from app.providers.base import LLMProvider

log = logging.getLogger(__name__)


class LocalRuleBasedLLMProvider(LLMProvider):
    """Used when no API key is configured. It never generates text: returning None tells each
    service to use its own rule-based / extractive path, which keeps every run deterministic."""

    @property
    def name(self) -> str:
        return "local-rule-based"

    def generate(self, system: str, user: str) -> str | None:
        return None


class OpenAICompatibleLLMProvider(LLMProvider):
    """Calls `{base_url}/chat/completions`. The key is only ever sent in the Authorization header."""

    def __init__(self, api_key: str, base_url: str, model: str, timeout: float = 15.0,
                 client: httpx.Client | None = None) -> None:
        self._model = model
        self._url = base_url.rstrip("/") + "/chat/completions"
        self._headers = {"Authorization": f"Bearer {api_key}"}
        self._client = client or httpx.Client(timeout=timeout)

    @property
    def name(self) -> str:
        return f"openai-compatible:{self._model}"

    @property
    def is_external(self) -> bool:
        return True

    def generate(self, system: str, user: str) -> str | None:
        payload = {
            "model": self._model,
            "temperature": 0,
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}],
        }
        try:
            response = self._client.post(self._url, json=payload, headers=self._headers)
            response.raise_for_status()
            content = response.json()["choices"][0]["message"]["content"]
            return content.strip() if isinstance(content, str) and content.strip() else None
        except (httpx.HTTPError, KeyError, IndexError, ValueError) as exc:
            # Log the error type only: messages can echo request details.
            log.warning("LLM call failed (%s); using deterministic fallback", type(exc).__name__)
            return None
