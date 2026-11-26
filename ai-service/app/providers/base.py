"""Provider interfaces. Services depend on these, never on a concrete vendor."""

from __future__ import annotations

from abc import ABC, abstractmethod
from collections.abc import Sequence

import numpy as np


class LLMProvider(ABC):
    """Text generation. `generate` returns None when no model is available or the call failed,
    in which case callers must use their deterministic fallback."""

    @property
    @abstractmethod
    def name(self) -> str: ...

    @property
    def is_external(self) -> bool:
        return False

    @abstractmethod
    def generate(self, system: str, user: str) -> str | None: ...


class EmbeddingProvider(ABC):
    """Maps texts to L2-normalised float32 vectors (so inner product equals cosine similarity)."""

    @property
    @abstractmethod
    def name(self) -> str: ...

    def fit(self, corpus: Sequence[str]) -> None:
        """Optional corpus statistics (used by the local TF-IDF provider). Default: nothing."""

    @abstractmethod
    def embed(self, texts: Sequence[str]) -> np.ndarray:
        """Return an array of shape (len(texts), dim)."""
