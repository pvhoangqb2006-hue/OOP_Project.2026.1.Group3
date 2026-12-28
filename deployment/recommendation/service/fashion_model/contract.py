"""The HTTP v1 contract and optional context from the Java backend."""

from datetime import date
from enum import StrEnum
from typing import Annotated, Literal

from pydantic import BaseModel, Field, StringConstraints, model_validator

MAX_CANDIDATES = 200
ProductId = Annotated[str, StringConstraints(min_length=1, max_length=64)]
Count = Annotated[int, Field(strict=True, ge=0)]


class Placement(StrEnum):
    HOME = "HOME"
    RELATED = "RELATED"
    PERSONALIZED = "PERSONALIZED"
    CART = "CART"


class Stage(StrEnum):
    COLD_START = "COLD_START"
    FIRST_INTERACTIONS = "FIRST_INTERACTIONS"
    PERSONALIZED = "PERSONALIZED"
    NEXT_PURCHASE = "NEXT_PURCHASE"


class Candidate(BaseModel):
    product_id: ProductId
    category_id: str
    brand: str
    price: Annotated[float, Field(ge=0, allow_inf_nan=False)]
    sold_count: Count


class PurchaseDay(BaseModel):
    day: date
    product_ids: Annotated[list[ProductId], Field(min_length=1, max_length=20)]


class Interaction(BaseModel):
    product_id: ProductId
    day: date
    kind: Literal["VIEW", "CLICK", "FAVORITE", "ADD_TO_CART"]


class PurchasedProduct(BaseModel):
    product_id: ProductId
    latest_day: date
    purchase_days: Annotated[int, Field(strict=True, ge=1)]


class ProductText(BaseModel):
    name: str = ""
    description: str = ""
    category: str = ""
    product_type_no: str = ""


class CatalogScope(BaseModel):
    """Complete eligibility before retrieval, plus metadata for items outside the artifact."""

    eligible_product_ids: list[ProductId]
    metadata: dict[ProductId, ProductText] = Field(default_factory=dict)


class Signals(BaseModel):
    """Optional server-owned context. An absent field carries no evidence."""

    observed_on: date | None = None
    returning_customer: Annotated[bool, Field(strict=True)] = False
    purchases: Annotated[list[PurchaseDay], Field(max_length=8)] = Field(default_factory=list)
    purchase_days_365: Count | None = None
    purchase_history: list[PurchasedProduct] | None = None
    interactions: Annotated[list[Interaction], Field(max_length=80)] = Field(default_factory=list)
    recent_sales: dict[ProductId, Count] = Field(default_factory=dict)
    recent_activity: dict[ProductId, Count] = Field(default_factory=dict)


class RecommendationRequest(BaseModel):
    request_id: Annotated[str, StringConstraints(min_length=1, max_length=128)]
    placement: Placement
    subject_id: str | None = None
    anchor: Candidate | None = None
    cart_product_ids: list[ProductId] = Field(default_factory=list)
    recent_product_ids: list[ProductId] = Field(default_factory=list)
    preferred_category_ids: list[str] = Field(default_factory=list)
    preferred_brands: list[str] = Field(default_factory=list)
    bought_together: dict[ProductId, Count] = Field(default_factory=dict)
    candidates: Annotated[list[Candidate], Field(max_length=MAX_CANDIDATES)]
    limit: Annotated[int, Field(strict=True, ge=1, le=50)]
    signals: Signals = Field(default_factory=Signals)
    catalog: CatalogScope | None = None
    catalog_key: Annotated[str, StringConstraints(min_length=1, max_length=128)] | None = None
    catalog_ref: Annotated[str, StringConstraints(min_length=1, max_length=128)] | None = None

    @model_validator(mode="after")
    def check_anchor(self):
        if (self.placement == Placement.RELATED) != (self.anchor is not None):
            raise ValueError("anchor is required for RELATED and only supported for RELATED")
        if (self.catalog_ref is not None and (self.catalog is not None or self.catalog_key is not None)
                or self.catalog_key is not None and self.catalog is None):
            raise ValueError("Invalid catalog reference")
        return self


class RankedItem(BaseModel):
    product_id: ProductId
    score: float
    reason_code: Literal["POPULAR", "CONTENT_MATCH", "REPEAT_PURCHASE", "COLLABORATIVE_MATCH", "NEXT_PURCHASE"]


class RecommendationResponse(BaseModel):
    version: str
    items: list[RankedItem]
    fallback: bool
    fallback_reason: str | None = None
    processing_ms: int
    request_id: str
    artifact_version: str
    stage: Stage
    weights: dict[str, float]
    unavailable_sources: list[str]
    catalog_matches: int
    eligible_count: int
    candidate_count: int
    retrieval_counts: dict[str, int]
    catalog_mode: Literal["ELIGIBLE_CATALOG", "LEGACY_CANDIDATES"]
    policy_route: Literal["popularity7", "repeat_pop", "hybrid"] | None = None
    catalog_cache_key: str | None = None
