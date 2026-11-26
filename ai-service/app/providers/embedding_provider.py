"""Embedding providers: local hashed TF-IDF (offline, deterministic) and an OpenAI-compatible client."""

from __future__ import annotations

import logging
import math
import zlib
from collections import Counter
from collections.abc import Sequence

import httpx
import numpy as np

from app.providers.base import EmbeddingProvider
from app.services.text import tokenize

log = logging.getLogger(__name__)


def _normalise(matrix: np.ndarray) -> np.ndarray:
    norms = np.linalg.norm(matrix, axis=1, keepdims=True)
    norms[norms == 0] = 1.0
    return (matrix / norms).astype(np.float32)


class LocalTfidfEmbeddingProvider(EmbeddingProvider):
    """Hashed TF-IDF vectors. Hashing uses crc32 (not Python's salted hash()) so results are
    identical across processes."""

    def __init__(self, dim: int = 4096) -> None:
        self._dim = dim
        self._idf = np.ones(dim, dtype=np.float32)
        self._default_idf = 1.0

    @property
    def name(self) -> str:
        return "local-tfidf"

    def _bucket(self, token: str) -> int:
        return zlib.crc32(token.encode("utf-8")) % self._dim

    def fit(self, corpus: Sequence[str]) -> None:
        doc_freq = np.zeros(self._dim, dtype=np.float32)
        for text in corpus:
            for bucket in {self._bucket(t) for t in tokenize(text)}:
                doc_freq[bucket] += 1
        n = max(len(corpus), 1)
        self._idf = (np.log((1 + n) / (1 + doc_freq)) + 1).astype(np.float32)
        self._default_idf = math.log(1 + n) + 1

    def embed(self, texts: Sequence[str]) -> np.ndarray:
        out = np.zeros((len(texts), self._dim), dtype=np.float32)
        for row, text in enumerate(texts):
            for token, count in Counter(tokenize(text)).items():
                bucket = self._bucket(token)
                out[row, bucket] += (1 + math.log(count)) * self._idf[bucket]
        return _normalise(out)


class OpenAICompatibleEmbeddingProvider(EmbeddingProvider):
    def __init__(self, api_key: str, base_url: str, model: str, timeout: float = 15.0,
                 client: httpx.Client | None = None) -> None:
        self._model = model
        self._url = base_url.rstrip("/") + "/embeddings"
        self._headers = {"Authorization": f"Bearer {api_key}"}
        self._client = client or httpx.Client(timeout=timeout)

    @property
    def name(self) -> str:
        return f"openai-compatible:{self._model}"

    def embed(self, texts: Sequence[str]) -> np.ndarray:
        vectors: list[list[float]] = []
        for start in range(0, len(texts), 64):
            batch = list(texts[start:start + 64])
            response = self._client.post(
                self._url, json={"model": self._model, "input": batch}, headers=self._headers)
            response.raise_for_status()
            data = sorted(response.json()["data"], key=lambda item: item["index"])
            vectors.extend(item["embedding"] for item in data)
        return _normalise(np.asarray(vectors, dtype=np.float32))
