"""Vector index over the knowledge base and destination attributes.

Uses FAISS (`IndexFlatIP` over L2-normalised vectors = exact cosine search) when `faiss` can be
imported, otherwise a NumPy matrix product with identical results. The active backend is logged
and reported by /health.
"""

from __future__ import annotations

import json
import logging
import re
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np

from app.models.schemas import Destination
from app.providers.base import EmbeddingProvider
from app.services.text import clean_markdown, term_set

log = logging.getLogger(__name__)

try:  # pragma: no cover - depends on the installed Python version / wheels
    import faiss  # type: ignore[import-not-found]

    _FAISS_AVAILABLE = True
except ImportError:  # pragma: no cover
    faiss = None
    _FAISS_AVAILABLE = False


@dataclass(frozen=True)
class Chunk:
    id: str
    kind: str  # "knowledge" | "destination"
    source: str
    title: str
    text: str
    terms: frozenset[str] = field(default_factory=frozenset, compare=False)


class VectorStore:
    """Exact inner-product search over normalised vectors."""

    def __init__(self, vectors: np.ndarray) -> None:
        self._vectors = np.ascontiguousarray(vectors, dtype=np.float32)
        self.backend = "faiss" if _FAISS_AVAILABLE else "numpy"
        self._index = None
        if _FAISS_AVAILABLE:  # pragma: no cover
            self._index = faiss.IndexFlatIP(self._vectors.shape[1])
            self._index.add(self._vectors)

    def __len__(self) -> int:
        return self._vectors.shape[0]

    def search(self, query: np.ndarray, k: int) -> list[tuple[int, float]]:
        k = min(k, len(self))
        q = np.ascontiguousarray(query.reshape(1, -1), dtype=np.float32)
        if self._index is not None:  # pragma: no cover
            scores, ids = self._index.search(q, k)
            return [(int(i), float(s)) for i, s in zip(ids[0], scores[0]) if i >= 0]
        scores = (self._vectors @ q[0])
        order = np.argsort(-scores, kind="stable")[:k]
        return [(int(i), float(scores[i])) for i in order]


def load_destinations(data_dir: Path) -> list[Destination]:
    raw = json.loads((data_dir / "destinations" / "destinations.json").read_text(encoding="utf-8"))
    return [Destination.model_validate(item) for item in raw["destinations"]]


def destination_text(d: Destination) -> str:
    return (
        f"{d.name} ({d.state}, {d.country}; nearest hub: {d.nearest_hub}). {d.description} "
        f"Interests: {', '.join(d.interests)}. Travel styles: {', '.join(d.travel_styles)}. "
        f"Activities: {', '.join(d.activities)}. Best seasons: {', '.join(d.best_seasons)}. "
        f"Typical budget level: {d.budget_tier}. Energy: {d.energy_level}. Crowds: {d.crowd_level}. "
        f"Accessibility: {d.accessibility_notes} Preparation: {d.visa_and_prep_notes}"
    )


def _slug(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


def load_knowledge_chunks(data_dir: Path) -> list[Chunk]:
    """One chunk per `##` section; the leading disclaimer blockquote is not indexed."""
    chunks: list[Chunk] = []
    for path in sorted((data_dir / "knowledge").glob("*.md")):
        lines = path.read_text(encoding="utf-8").splitlines()
        doc_title = next((clean_markdown(l) for l in lines if l.startswith("# ")), path.stem)
        section, body = None, []

        def flush() -> None:
            if section and any(b.strip() for b in body):
                text = "\n".join(body).strip()
                full = f"{doc_title} - {section}. {text}"
                chunks.append(Chunk(f"kb:{path.stem}#{_slug(section)}", "knowledge", path.name,
                                    f"{doc_title} - {section}", text, term_set(full)))

        for line in lines:
            if line.startswith("## "):
                flush()
                section, body = clean_markdown(line), []
            elif section and not line.startswith(">"):
                body.append(line)
        flush()
    return chunks


class KnowledgeIndex:
    """Chunks + embeddings + vector store."""

    def __init__(self, chunks: list[Chunk], store: VectorStore, embedder: EmbeddingProvider,
                 destinations: list[Destination]) -> None:
        self.chunks = chunks
        self.destinations = destinations
        self._store = store
        self._embedder = embedder
        self._by_id = {c.id: i for i, c in enumerate(chunks)}

    @property
    def backend(self) -> str:
        return self._store.backend

    @property
    def embedder_name(self) -> str:
        return self._embedder.name

    @classmethod
    def build(cls, data_dir: Path, embedder: EmbeddingProvider,
              local_fallback: EmbeddingProvider | None = None) -> "KnowledgeIndex":
        destinations = load_destinations(data_dir)
        chunks = load_knowledge_chunks(data_dir)
        for d in destinations:
            text = destination_text(d)
            chunks.append(Chunk(f"dest:{d.id}", "destination", "destinations.json", d.name, text,
                                term_set(text)))
        texts = [f"{c.title}. {c.text}" for c in chunks]
        try:
            embedder.fit(texts)
            vectors = embedder.embed(texts)
        except Exception as exc:  # external embedding API down: rebuild with the local provider
            if local_fallback is None:
                raise
            log.warning("Embedding provider %s failed (%s); falling back to %s",
                        embedder.name, type(exc).__name__, local_fallback.name)
            embedder = local_fallback
            embedder.fit(texts)
            vectors = embedder.embed(texts)
        store = VectorStore(vectors)
        log.info("Vector index built: %d chunks, backend=%s, embeddings=%s",
                 len(chunks), store.backend, embedder.name)
        return cls(chunks, store, embedder, destinations)

    def search_text(self, query: str, k: int, kinds: frozenset[str] | None = None) -> list[tuple[Chunk, float]]:
        """Top-k chunks (optionally restricted to some kinds) by cosine similarity to `query`."""
        if not query.strip():
            return []
        vector = self._embedder.embed([query])[0]
        hits = self._store.search(vector, len(self.chunks))
        results = [(self.chunks[i], s) for i, s in hits if kinds is None or self.chunks[i].kind in kinds]
        return results[:k]

    def destination_similarities(self, query: str) -> dict[str, float]:
        hits = self.search_text(query, len(self.chunks), frozenset({"destination"}))
        return {c.id.removeprefix("dest:"): s for c, s in hits}
