"""Strict Pydantic v2 schemas for every request and response of the AI service.

All models forbid unknown fields. Free text from users is treated as untrusted: anything an LLM
returns is parsed into these models and rejected if it does not fit.
"""

from __future__ import annotations

from typing import Any, Literal

from pydantic import BaseModel, ConfigDict, Field, model_validator

TravelParty = Literal["solo", "couple", "family", "friends"]
BudgetTier = Literal["MINIMUM", "RECOMMENDED", "COMFORTABLE", "PREMIUM"]
Level = Literal["low", "medium", "high"]
Season = Literal["winter", "spring", "summer", "monsoon", "autumn"]
Scope = Literal["domestic", "international"]
Interest = Literal[
    "beaches", "food", "nightlife", "relaxation", "heritage", "culture", "adventure", "nature",
    "hill-station", "spiritual", "wellness", "photography", "shopping", "wildlife", "backpacker",
]
INTERESTS: tuple[str, ...] = Interest.__args__  # type: ignore[attr-defined]
BUDGET_ORDER: tuple[str, ...] = ("MINIMUM", "RECOMMENDED", "COMFORTABLE", "PREMIUM")


class StrictModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


# --------------------------------------------------------------------------- travel context


class TravelContext(StrictModel):
    """Controlled schema that natural-language trip descriptions are reduced to."""

    duration_days: int | None = Field(default=None, ge=1, le=60)
    travelers: int | None = Field(default=None, ge=1, le=30)
    party: TravelParty | None = None
    budget_tier: BudgetTier | None = None
    interests: list[Interest] = Field(default_factory=list, max_length=8)
    energy_level: Level | None = None
    crowd_preference: Level | None = None
    season: Season | None = None
    scope: Scope | None = None
    extraction_method: Literal["rules", "llm", "preferences"] = "rules"

    def is_empty(self) -> bool:
        return not any(
            [self.duration_days, self.travelers, self.party, self.budget_tier, self.interests,
             self.energy_level, self.crowd_preference, self.season, self.scope]
        )


class ExtractContextRequest(StrictModel):
    text: str = Field(min_length=1, max_length=2000)


class ExtractContextResponse(StrictModel):
    context: TravelContext


# --------------------------------------------------------------------------- destinations


class Destination(StrictModel):
    id: str
    name: str
    state: str
    country: str
    nearest_hub: str
    latitude: float = Field(ge=-90.0, le=90.0)
    longitude: float = Field(ge=-180.0, le=180.0)
    image_url: str
    image_credit: str
    description: str
    interests: list[str]
    travel_styles: list[str]
    ideal_duration_days: tuple[int, int]
    budget_tier: BudgetTier
    best_seasons: list[str]
    activities: list[str]
    energy_level: Level
    crowd_level: Level
    accessibility_notes: str
    visa_and_prep_notes: str


# --------------------------------------------------------------------------- recommendation


class RecommendRequest(StrictModel):
    query: str | None = Field(default=None, max_length=2000)
    context: TravelContext | None = None
    # Untrusted profile JSON forwarded by Spring Boot; only known keys are read.
    preferences: dict[str, Any] | None = None

    @model_validator(mode="after")
    def _needs_some_input(self) -> "RecommendRequest":
        has_query = bool(self.query and self.query.strip())
        if not (has_query or self.context or self.preferences):
            raise ValueError("provide at least one of query, context or preferences")
        return self


class FactorScore(StrictModel):
    name: str
    score: float = Field(ge=0.0, le=1.0)
    weight: float = Field(ge=0.0, le=1.0, description="effective weight after renormalising over applied factors")
    contribution: float = Field(description="points added to the 0-100 total: score * weight * 100")
    applied: bool
    detail: str


class Recommendation(StrictModel):
    rank: int = Field(ge=1)
    destination_id: str
    name: str
    country: str
    region: str
    state: str
    latitude: float = Field(ge=-90.0, le=90.0)
    longitude: float = Field(ge=-180.0, le=180.0)
    image_url: str
    nearest_hub: str
    budget_tier: BudgetTier
    ideal_duration_days: tuple[int, int]
    score: float = Field(ge=0.0, le=100.0, description="sum of factor contributions")
    semantic_similarity: float | None
    factors: list[FactorScore]
    explanation: str
    highlights: list[str]
    visa_and_prep_notes: str


class RecommendResponse(StrictModel):
    context: TravelContext
    shortlist_size: int
    recommendations: list[Recommendation]
    generated_by: str


# --------------------------------------------------------------------------- RAG


class AskRequest(StrictModel):
    question: str = Field(min_length=3, max_length=500)


class Source(StrictModel):
    id: str
    title: str
    source: str
    kind: Literal["knowledge", "destination"]
    score: float
    excerpt: str


class AskResponse(StrictModel):
    answer: str
    grounded: bool
    refused: bool
    top_similarity: float
    term_coverage: float
    sources: list[Source]
    generated_by: str


# --------------------------------------------------------------------------- readiness explanation


class ReadinessFactorIn(StrictModel):
    name: str = Field(max_length=100)
    score: float
    weight: float | None = None


class CriticalTaskIn(StrictModel):
    title: str = Field(max_length=200)
    status: str | None = Field(default=None, max_length=50)
    reason: str | None = Field(default=None, max_length=300)


class RecoveryActionIn(StrictModel):
    type: str = Field(max_length=60)
    description: str = Field(max_length=300)


class ExplainReadinessRequest(StrictModel):
    score: float = Field(ge=0.0, le=100.0)
    band: str = Field(max_length=40)
    at_risk: bool
    days_to_departure: int | None = None
    budget_shortfall: float | None = None
    currency_code: str | None = Field(default=None, max_length=3)
    factors: list[ReadinessFactorIn] = Field(default_factory=list, max_length=12)
    critical_tasks: list[CriticalTaskIn] = Field(default_factory=list, max_length=20)
    recovery_actions: list[RecoveryActionIn] = Field(default_factory=list, max_length=10)


class ExplainReadinessResponse(StrictModel):
    explanation: str
    key_risks: list[str]
    next_steps: list[str]
    generated_by: str
