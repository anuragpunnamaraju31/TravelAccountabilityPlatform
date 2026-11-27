"""Hybrid destination recommender.

Stage 1 scores every candidate on five attribute dimensions and keeps a shortlist (Top-K internal).
Stage 2 adds semantic similarity (query vs destination text) for the shortlist, recombines all six
dimensions, and returns the Top-3 with the full per-dimension breakdown.

Only dimensions the traveller actually specified are "applied"; their weights are renormalised to
sum to 1, so the total (0-100) is exactly the sum of the reported contributions.
"""

from __future__ import annotations

import re
from dataclasses import dataclass

from app.config import Settings
from app.models.schemas import (
    BUDGET_ORDER, Destination, FactorScore, Recommendation, RecommendResponse, TravelContext,
)
from app.services.context_extractor import context_from_preferences, extract_context
from app.providers.base import LLMProvider
from app.vectorstore.faiss_store import KnowledgeIndex

BASE_WEIGHTS = {
    "interest_overlap": 0.30,
    "budget_compatibility": 0.20,
    "duration_fit": 0.15,
    "season_fit": 0.10,
    "energy_mood_match": 0.10,
    "semantic_similarity": 0.15,
}
_LEVELS = ("low", "medium", "high")
_CROWD_SCORE = {"low": 1.0, "medium": 0.6, "high": 0.2}


# Deterministic Indian macro-regions. A query that names one narrows the pool to these states
# (only when at least three catalogue destinations match, so the Top-3 can always be filled).
REGION_STATES: dict[str, frozenset[str]] = {
    "south": frozenset({"Kerala", "Karnataka", "Tamil Nadu", "Puducherry", "Andhra Pradesh", "Telangana"}),
    "north": frozenset({"Himachal Pradesh", "Uttarakhand", "Ladakh"}),
    "west": frozenset({"Rajasthan", "Goa", "Gujarat"}),
    "east_northeast": frozenset({"West Bengal", "Meghalaya", "Andaman and Nicobar Islands"}),
}
_REGION_PATTERNS: dict[str, tuple[str, ...]] = {
    "south": (r"\bsouth(?:ern)?\s+india\b", r"\bsouth\s+indian\b"),
    "north": (r"\bnorth(?:ern)?\s+india\b", r"\bnorth\s+indian\b", r"\bhimalaya[sn]?\b"),
    "west": (r"\bwest(?:ern)?\s+india\b", r"\bwest\s+indian\b"),
    "east_northeast": (r"\beast(?:ern)?\s+india\b", r"\bnorth[\s-]?east(?:ern)?\b", r"\beast\s*/\s*north[\s-]?east\b"),
}


def detect_regions(query: str | None) -> list[str]:
    """Macro-regions named in the free text, in a fixed order. Pure keyword matching, no model involved."""
    if not query:
        return []
    text = query.lower()
    return [name for name, patterns in _REGION_PATTERNS.items() if any(re.search(p, text) for p in patterns)]


@dataclass(frozen=True)
class _Raw:
    score: float
    applied: bool
    detail: str


def _interest(d: Destination, ctx: TravelContext) -> _Raw:
    if not ctx.interests and not ctx.party:
        return _Raw(0.0, False, "no interests or travel style specified")
    parts, weights, notes = [], [], []
    if ctx.interests:
        common = sorted(set(ctx.interests) & set(d.interests))
        parts.append(len(common) / len(ctx.interests))
        weights.append(0.8 if ctx.party else 1.0)
        notes.append(f"matches {len(common)} of {len(ctx.interests)} requested interests"
                     + (f" ({', '.join(common)})" if common else ""))
    if ctx.party:
        fits = ctx.party in d.travel_styles
        parts.append(1.0 if fits else 0.0)
        weights.append(0.2 if ctx.interests else 1.0)
        notes.append(f"{'suits' if fits else 'is not typically recommended for'} {ctx.party} travel")
    score = sum(p * w for p, w in zip(parts, weights)) / sum(weights)
    return _Raw(score, True, "; ".join(notes))


def _budget(d: Destination, ctx: TravelContext) -> _Raw:
    if not ctx.budget_tier:
        return _Raw(0.0, False, "no budget level specified")
    gap = BUDGET_ORDER.index(d.budget_tier) - BUDGET_ORDER.index(ctx.budget_tier)
    score = max(0.0, 1.0 - (0.45 * gap if gap > 0 else 0.2 * -gap))
    relation = "matches" if gap == 0 else "is above" if gap > 0 else "is below"
    return _Raw(score, True, f"typical {d.budget_tier} level {relation} the requested {ctx.budget_tier} budget")


def _duration(d: Destination, ctx: TravelContext) -> _Raw:
    if not ctx.duration_days:
        return _Raw(0.0, False, "no trip length specified")
    lo, hi = d.ideal_duration_days
    n = ctx.duration_days
    off = 0 if lo <= n <= hi else (lo - n if n < lo else n - hi)
    score = max(0.0, 1.0 - 0.25 * off)
    where = "within" if off == 0 else f"{off} day(s) outside"
    return _Raw(score, True, f"{n} days is {where} the ideal {lo}-{hi} days")


def _season(d: Destination, ctx: TravelContext) -> _Raw:
    if not ctx.season:
        return _Raw(0.0, False, "no travel season specified")
    ok = ctx.season in d.best_seasons
    return _Raw(1.0 if ok else 0.2, True,
                f"{ctx.season} is {'among' if ok else 'not among'} the best seasons ({', '.join(d.best_seasons)})")


def _mood(d: Destination, ctx: TravelContext) -> _Raw:
    parts, notes = [], []
    if ctx.energy_level:
        step = abs(_LEVELS.index(d.energy_level) - _LEVELS.index(ctx.energy_level))
        parts.append(1.0 - 0.5 * step)
        notes.append(f"{d.energy_level} energy vs requested {ctx.energy_level}")
    if ctx.crowd_preference:
        step = abs(_LEVELS.index(d.crowd_level) - _LEVELS.index(ctx.crowd_preference))
        parts.append(_CROWD_SCORE[d.crowd_level] if ctx.crowd_preference == "low" else 1.0 - 0.5 * step)
        notes.append(f"{d.crowd_level} crowds vs requested {ctx.crowd_preference}")
    if not parts:
        return _Raw(0.0, False, "no energy or crowd preference specified")
    return _Raw(sum(parts) / len(parts), True, "; ".join(notes))


_ATTRIBUTE_FUNCS = {
    "interest_overlap": _interest,
    "budget_compatibility": _budget,
    "duration_fit": _duration,
    "season_fit": _season,
    "energy_mood_match": _mood,
}


def _combine(raws: dict[str, _Raw]) -> list[FactorScore]:
    applied_total = sum(BASE_WEIGHTS[n] for n, r in raws.items() if r.applied)
    factors = []
    for name, raw in raws.items():
        weight = BASE_WEIGHTS[name] / applied_total if raw.applied and applied_total else 0.0
        factors.append(FactorScore(
            name=name, score=round(raw.score, 4), weight=round(weight, 4),
            contribution=round(raw.score * weight * 100, 2), applied=raw.applied, detail=raw.detail))
    return factors


def _total(factors: list[FactorScore]) -> float:
    # Per-factor rounding can overshoot a perfect score by a cent; the scale is defined as 0-100.
    return min(100.0, round(sum(f.contribution for f in factors), 2))


class Recommender:
    def __init__(self, index: KnowledgeIndex, llm: LLMProvider, settings: Settings) -> None:
        self._index = index
        self._llm = llm
        self._shortlist_k = max(3, settings.shortlist_k)

    def recommend(self, query: str | None, context: TravelContext | None,
                  preferences: dict | None) -> RecommendResponse:
        ctx = self._resolve_context(query, context, preferences)
        candidates = self._candidates(ctx)
        regions = detect_regions(query)
        region_pool = [d for d in candidates if any(d.state in REGION_STATES[r] for r in regions)]
        region_applied = len(region_pool) >= 3
        if region_applied:
            candidates = region_pool

        # Stage 1: attribute scores for every candidate -> shortlist.
        stage1 = []
        for d in candidates:
            raws = {n: f(d, ctx) for n, f in _ATTRIBUTE_FUNCS.items()}
            stage1.append((d, raws, _total(_combine({**raws, "semantic_similarity": _Raw(0, False, "")}))))
        stage1.sort(key=lambda item: (-item[2], item[0].name))
        shortlist = stage1[: self._shortlist_k]

        # Stage 2: semantic similarity for the shortlist, recombine all six dimensions.
        sem_text = self._semantic_text(query, ctx)
        similarities = self._index.destination_similarities(sem_text) if sem_text else {}
        best = max((similarities.get(d.id, 0.0) for d, _, _ in shortlist), default=0.0)
        scored = []
        for d, raws, _ in shortlist:
            cos = similarities.get(d.id)
            if cos is not None and best > 0:
                raws = {**raws, "semantic_similarity": _Raw(
                    max(0.0, cos) / best, True,
                    f"cosine similarity {cos:.3f} to the request (scaled against the best shortlisted match)")}
            else:
                raws = {**raws, "semantic_similarity": _Raw(0.0, False, "no free-text request to compare")}
            factors = _combine(raws)
            scored.append((d, factors, _total(factors), cos))
        scored.sort(key=lambda item: (-item[2], item[0].name))

        recs = [self._build(rank, d, factors, total, cos)
                for rank, (d, factors, total, cos) in enumerate(scored[:3], start=1)]
        if region_applied:
            label = " + ".join(r.replace("_", "/") for r in regions)
            for r in recs:
                r.explanation += f" Results were limited to the {label} region you asked for."
        if ctx.scope == "international" and all(r.country == "India" for r in recs):
            for r in recs:  # be explicit instead of silently ignoring the request
                r.explanation += " Note: this catalogue currently covers Indian destinations only."
        return RecommendResponse(
            context=ctx, shortlist_size=len(shortlist), recommendations=recs,
            generated_by=f"weighted-scoring+{self._index.embedder_name}+{self._index.backend}")

    # ------------------------------------------------------------------ helpers

    def _resolve_context(self, query: str | None, context: TravelContext | None,
                         preferences: dict | None) -> TravelContext:
        base = context_from_preferences(preferences).model_dump(exclude={"extraction_method"})
        parsed = context
        if parsed is None and query and query.strip():
            parsed = extract_context(query, self._llm)
        if parsed is not None:
            for key, value in parsed.model_dump(exclude={"extraction_method"}).items():
                if value not in (None, []):  # explicit request overrides stored preferences
                    base[key] = value
        method = parsed.extraction_method if parsed is not None else "preferences"
        return TravelContext(**base, extraction_method=method)

    def _candidates(self, ctx: TravelContext) -> list[Destination]:
        all_dest = self._index.destinations
        if ctx.scope:
            wanted = [d for d in all_dest if (d.country == "India") == (ctx.scope == "domestic")]
            if len(wanted) >= 3:
                return wanted
        return list(all_dest)

    @staticmethod
    def _semantic_text(query: str | None, ctx: TravelContext) -> str:
        if query and query.strip():
            return query.strip()
        return " ".join(ctx.interests + ([ctx.party] if ctx.party else []))

    @staticmethod
    def _build(rank: int, d: Destination, factors: list[FactorScore], total: float,
               cos: float | None) -> Recommendation:
        top = sorted((f for f in factors if f.applied), key=lambda f: -f.contribution)[:2]
        reasons = "; ".join(f"{f.name.replace('_', ' ')}: {f.detail}" for f in top) or "no specific preferences were given"
        explanation = f"{d.name} ranks #{rank} with {total:.1f}/100. Strongest signals - {reasons}."
        return Recommendation(
            rank=rank, destination_id=d.id, name=d.name, country=d.country, region=d.state, state=d.state, latitude=d.latitude,
            longitude=d.longitude, image_url=d.image_url, nearest_hub=d.nearest_hub, budget_tier=d.budget_tier,
            ideal_duration_days=d.ideal_duration_days,
            score=total, semantic_similarity=None if cos is None else round(cos, 4), factors=factors,
            explanation=explanation, highlights=d.activities[:3], visa_and_prep_notes=d.visa_and_prep_notes)
