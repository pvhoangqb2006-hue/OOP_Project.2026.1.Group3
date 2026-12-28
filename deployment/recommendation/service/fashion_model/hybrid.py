"""Retrieve from the eligible catalog, then fuse ranks inside the retrieved pool."""

from collections import Counter, defaultdict
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from itertools import chain
from time import perf_counter

import numpy as np
from scipy import sparse
from sklearn.preprocessing import normalize

from .content import ContentEncoder, input_from_product
from .contract import MAX_CANDIDATES, Placement, RankedItem, RecommendationRequest, RecommendationResponse, Stage
from .release import Release

POPULAR = "POPULAR"
CONTENT = "CONTENT_MATCH"
REPEAT = "REPEAT_PURCHASE"
CF = "COLLABORATIVE_MATCH"
SEQUENCE = "NEXT_PURCHASE"
QUOTA = {POPULAR: 75, CONTENT: 75, REPEAT: 20, CF: 30}
RANK_OFFSET = 20
MAX_SEEDS = 20
STORE_TIMEZONE = timezone(timedelta(hours=7))
INTERACTION_WEIGHTS = {"VIEW": 1, "CLICK": 2, "FAVORITE": 3, "ADD_TO_CART": 4}


@dataclass
class Profile:
    seeds: dict[str, float]
    purchases: dict[date, set[str]]
    observed_on: date
    related_personalization: float | None = None

    @property
    def bought(self):
        return set().union(*self.purchases.values())


@dataclass
class Eligibility:
    product_ids: frozenset[str]
    known: np.ndarray
    matches: int


@dataclass
class Ranking:
    stage: Stage
    candidates: list[str]
    rankings: dict[str, list[str]]
    weights: dict[str, float]
    unavailable: list[str]
    eligibility: Eligibility


def take_unique(products, limit):
    result = {}
    for product in products:
        result[product] = None
        if len(result) == limit:
            break
    return list(result)


def interaction_seeds(request: RecommendationRequest, observed: date, family=None) -> dict[str, float]:
    """Keep the strongest recent interaction per article, with time decay."""
    seeds = {}

    def add(product, weight):
        seeds[product] = max(seeds.get(product, 0.0), weight)

    if request.placement in (Placement.CART, Placement.PERSONALIZED):
        for product in request.cart_product_ids:
            add(product, INTERACTION_WEIGHTS["ADD_TO_CART"])
    for event in request.signals.interactions:
        age = (observed - event.day).days
        if 0 <= age <= 30:
            add(event.product_id, INTERACTION_WEIGHTS[event.kind] * 0.5 ** (age / 7))
    for i, product in enumerate(take_unique(request.recent_product_ids, MAX_SEEDS)):
        if product not in seeds:
            add(product, 1 / (1 + 0.15 * i))
    if family is not None:
        # Java sends interactions newest first, even when their calendar day is identical.
        # Keep the most recent colour and the strongest action, once per style.
        styles = {}
        for product in chain((e.product_id for e in request.signals.interactions), request.recent_product_ids, seeds):
            if product in seeds:
                key = family(product)
                latest, strongest = styles.get(key, (product, 0.0))
                styles[key] = latest, max(strongest, seeds[product])
        adjusted = {product: weight / (1 + 0.10 * position)
                    for position, (product, weight) in enumerate(styles.values())}
        return dict(sorted(adjusted.items(), key=lambda pair: -pair[1])[:MAX_SEEDS])
    selected = sorted(seeds, key=lambda product: (-seeds[product], product))[:MAX_SEEDS]
    return {product: seeds[product] for product in selected}


def build_profile(request: RecommendationRequest, family=None) -> Profile:
    observed = request.signals.observed_on or datetime.now(STORE_TIMEZONE).date()
    purchases = defaultdict(set)
    for basket in request.signals.purchases:
        if basket.day <= observed:
            purchases[basket.day].update(basket.product_ids)
    purchases = dict(sorted(purchases.items(), reverse=True))
    seeds = interaction_seeds(request, observed, family)

    def add(product, weight):
        seeds[product] = max(seeds.get(product, 0.0), weight)

    if request.anchor and request.placement != Placement.RELATED:
        add(request.anchor.product_id, 6.0)
    for i, basket in enumerate(purchases.values()):
        for product in basket:
            add(product, 2 / (1 + i))
    if request.placement == Placement.RELATED:
        anchor_id = request.anchor.product_id
        seeds.pop(anchor_id, None)
        if family is not None:
            seeds = {p: w for p, w in seeds.items() if family(p) != family(anchor_id)}
        selected = sorted(seeds, key=lambda product: (-seeds[product], product))[:MAX_SEEDS - 1]
        # A new style adds 25% of personal context, capped at 80% so the viewed item stays relevant.
        personalization = min(0.8, 0.25 * len(selected))
        total = sum(seeds[product] for product in selected)
        blended = {product: seeds[product] / total * personalization for product in selected}
        blended[anchor_id] = 1.0 - personalization
        return Profile(blended, purchases, observed, personalization)
    selected = sorted(seeds, key=lambda product: (-seeds[product], product))[:MAX_SEEDS]
    return Profile({product: seeds[product] for product in selected}, purchases, observed)


class HybridRanker:
    related_family = None

    def __init__(self, release: Release):
        self.release = release
        self.models = release.models
        self.ids = self.models.article_ids.tolist()
        self.index = {product: i for i, product in enumerate(self.ids)}
        self.content_index = self.models.content.T.tocsr()
        self.encoder = ContentEncoder(self.models.vocabulary)
        self.sequence_gap = release.manifest["training"]["sequence_max_gap_days"]
        self.cf_weight = release.manifest["policy"]["cf_weight"]
        self.popular_recent = self.popularity_order(self.models.popularity_recent)
        self.popular_historical = self.popularity_order(self.models.popularity_historical)

    @staticmethod
    def popularity_order(counts):
        rows = np.flatnonzero(counts > 0)
        # Article row indices already follow the source string ordering.
        return rows[np.lexsort((rows, -counts[rows]))].tolist()

    def eligibility_for(self, product_ids) -> Eligibility:
        ids = frozenset(product_id for product_id in product_ids if product_id.strip())
        rows = [self.index[product_id] for product_id in ids if product_id in self.index]
        known = np.zeros(len(self.ids), dtype=bool)
        known[rows] = True
        return Eligibility(ids, known, len(rows))

    def prepare(self, request: RecommendationRequest, catalog_eligibility: Eligibility | None = None) -> Ranking:
        eligible = catalog_eligibility
        if eligible is None:
            ids = request.catalog.eligible_product_ids if request.catalog is not None else (
                item.product_id for item in request.candidates
            )
            eligible = self.eligibility_for(ids)
        exclusions = set(request.cart_product_ids) if request.placement == Placement.CART else set()
        if request.anchor:
            exclusions.add(request.anchor.product_id)
        if exclusions:
            known = eligible.known.copy()
            for item in exclusions:
                row = self.index.get(item)
                if row is not None:
                    known[row] = False
            eligible = Eligibility(eligible.product_ids - exclusions, known, int(known.sum()))

        profile = build_profile(request, self.related_family if request.placement == Placement.RELATED else None)
        stage = Stage.COLD_START
        if profile.seeds or request.preferred_category_ids or request.preferred_brands:
            stage = Stage.FIRST_INTERACTIONS
        if len(profile.seeds) >= 3 or len(profile.purchases) >= 2:
            stage = Stage.PERSONALIZED
        latest_day = next(iter(profile.purchases), None)
        sequence_ready = (
            request.signals.returning_customer and len(profile.purchases) >= 2
            and (profile.observed_on - latest_day).days <= self.sequence_gap
        )

        rankings = {POPULAR: self.popularity(request, eligible)}
        if stage != Stage.COLD_START:
            rankings[CONTENT] = self.content(request, profile, eligible)
        if profile.purchases:
            rankings[REPEAT] = repeat_order(profile, eligible.product_ids)
        cf_supported = 0
        if len(profile.seeds) >= 3:
            cf, cf_supported = self.graph_order(
                self.models.collaborative, profile.seeds, eligible.product_ids,
                profile.bought | set(profile.seeds),
            )
            rankings[CF] = cf[:QUOTA[CF]]

        retrieved = (
            product for source, quota in QUOTA.items() for product in rankings.get(source, ())[:quota]
        )
        # Sequence is scored after this list is fixed and cannot consume a retrieval slot.
        candidates = take_unique(chain(retrieved, rankings[POPULAR]), MAX_CANDIDATES)
        if len(candidates) < MAX_CANDIDATES and len(candidates) < len(eligible.product_ids):
            candidates = take_unique(chain(candidates, sorted(eligible.product_ids)), MAX_CANDIDATES)

        if sequence_ready:
            last_basket = sorted(profile.purchases[latest_day])[:self.release.manifest["training"]["basket_cap"]]
            sequence, _ = self.graph_order(
                self.models.sequential, dict.fromkeys(last_basket, 1 / len(last_basket)), set(candidates),
            )
            rankings[SEQUENCE] = sequence
            if sequence:
                stage = Stage.NEXT_PURCHASE
        weights = self.policy(stage, profile, cf_supported)
        unavailable = [
            source for source, weight in weights.items() if weight > 0 and not rankings.get(source)
        ]
        if self.cf_weight > 0 and len(profile.seeds) >= 3 and not cf_supported:
            unavailable.append(CF)
        if sequence_ready and not rankings[SEQUENCE]:
            unavailable.append(SEQUENCE)
        return Ranking(stage, candidates, rankings, weights, unavailable, eligible)

    def policy(self, stage, profile, cf_supported):
        if profile.related_personalization is not None:
            personalization = profile.related_personalization
            popularity = 0.35 - 0.25 * personalization
            collaborative = self.cf_weight * min(1.0, cf_supported / 3) * personalization
            repeat = 0.15 * personalization if profile.purchases else 0.0
            sequence = 0.15 * personalization if stage == Stage.NEXT_PURCHASE else 0.0
            return {POPULAR: popularity, CONTENT: 1.0 - popularity - collaborative - repeat - sequence,
                    CF: collaborative, REPEAT: repeat, SEQUENCE: sequence}
        if stage == Stage.COLD_START:
            return {POPULAR: 1.0}
        if stage == Stage.FIRST_INTERACTIONS:
            return {POPULAR: 0.35, CONTENT: 0.65}
        weights = {POPULAR: 0.25, CONTENT: 0.20}
        if profile.purchases:
            weights[REPEAT] = 0.30
        cf_weight = self.cf_weight * min(1.0, cf_supported / 3)
        seq_weight = 0.15 if stage == Stage.NEXT_PURCHASE else 0.0
        base = (1 - cf_weight - seq_weight) / sum(weights.values())
        weights = {source: base * weight for source, weight in weights.items()}
        if self.cf_weight > 0:
            weights[CF] = cf_weight
        if seq_weight:
            weights[SEQUENCE] = seq_weight
        return weights

    def popularity(self, request, eligible):
        signals = request.signals
        sold = {item.product_id: item.sold_count for item in request.candidates if item.sold_count}
        live_ids = sold.keys() | signals.recent_sales.keys() | signals.recent_activity.keys()
        live = sorted(
            (item for item in live_ids if item in eligible.product_ids and (
                sold.get(item, 0) or signals.recent_sales.get(item, 0) or signals.recent_activity.get(item, 0)
            )),
            key=lambda item: (
                -signals.recent_sales.get(item, 0), -signals.recent_activity.get(item, 0),
                -sold.get(item, 0), item,
            ),
        )
        historical = (
            self.ids[row] for row in chain(self.popular_recent, self.popular_historical)
            if eligible.known[row]
        )
        return take_unique(chain(live, historical), MAX_CANDIDATES)

    def content(self, request, profile, eligible):
        external_ids = []
        inputs = []
        if request.catalog is not None:
            for product_id, metadata in request.catalog.metadata.items():
                if product_id not in self.index and (
                    product_id in eligible.product_ids or product_id in profile.seeds
                ):
                    external_ids.append(product_id)
                    inputs.append(input_from_product(metadata))
        external = self.encoder.transform(inputs)
        outer_index = {product: i for i, product in enumerate(external_ids)}
        seeds, weights = [], []
        for product, strength in profile.seeds.items():
            if product in self.index:
                seeds.append(self.models.content[self.index[product]])
                weights.append(strength)
            elif product in outer_index:
                seeds.append(external[outer_index[product]])
                weights.append(strength)
        ranked = []
        if seeds and self.models.vocabulary.dimensions:
            blend = sparse.csr_matrix(np.asarray(weights, dtype=np.float32)[None, :])
            query = normalize(blend @ sparse.vstack(seeds, format="csr"))
            match = query @ self.content_index
            valid = (match.data >= 0.05) & eligible.known[match.indices]
            seed_rows = [self.index[product] for product in profile.seeds if product in self.index]
            valid &= ~np.isin(match.indices, seed_rows)
            rows, values = best_matches(match.indices[valid], match.data[valid], QUOTA[CONTENT])
            ranked.extend((self.ids[row], float(value)) for row, value in zip(rows, values))
            if external_ids:
                scores = (query @ external.T).tocoo()
                ranked.extend(
                    (external_ids[i], float(score)) for i, score in zip(scores.col, scores.data)
                    if score >= 0.05 and external_ids[i] in eligible.product_ids
                    and external_ids[i] not in profile.seeds
                )
            ranked.sort(key=lambda entry: (-entry[1], entry[0]))
        # Legacy callers can still provide category and brand without supplying a feature vector.
        categories = set(request.preferred_category_ids)
        brands = {brand.casefold() for brand in request.preferred_brands}
        if request.anchor:
            categories.add(request.anchor.category_id)
        matching = sorted(
            (item for item in request.candidates
             if item.product_id in eligible.product_ids and item.product_id not in profile.seeds
             and (item.category_id in categories or item.brand.casefold() in brands)),
            key=lambda item: (item.category_id not in categories, -item.sold_count, item.product_id),
        )
        return take_unique(chain((product for product, _ in ranked), (item.product_id for item in matching)),
                           QUOTA[CONTENT])

    def graph_order(self, graph, seeds, allowed, exclude=frozenset()):
        scores = defaultdict(float)
        supported = 0
        for product, weight in seeds.items():
            row = self.index.get(product)
            if row is None:
                continue
            low, high = graph.indptr[row:row + 2]
            found = False
            for column, strength in zip(graph.indices[low:high], graph.data[low:high]):
                candidate = self.ids[column]
                if candidate in allowed and candidate not in exclude:
                    scores[candidate] += weight * float(strength)
                    found = True
            supported += found
        return sorted(scores, key=lambda item: (-scores[item], item)), supported

    def rank_result(self, request, result):
        return rank_items(result, request.limit)

    def recommend(self, request: RecommendationRequest, catalog_eligibility: Eligibility | None = None) -> RecommendationResponse:
        started = perf_counter()
        result = self.prepare(request, catalog_eligibility)
        items, weights = self.rank_result(request, result)
        fallback_reason = None
        unavailable = result.unavailable if result.candidates else []
        if result.candidates and not weights:
            fallback_reason = "NO_MODEL_SIGNAL"
        elif unavailable:
            fallback_reason = "PARTIAL_MODEL_COVERAGE"
        return RecommendationResponse(
            version=self.release.version, items=items,
            fallback=fallback_reason is not None, fallback_reason=fallback_reason,
            processing_ms=int((perf_counter() - started) * 1000), request_id=request.request_id,
            artifact_version=self.release.manifest["release"], stage=result.stage,
            weights=weights, unavailable_sources=unavailable,
            catalog_matches=result.eligibility.matches, eligible_count=len(result.eligibility.product_ids),
            candidate_count=len(result.candidates),
            retrieval_counts={source: len(ranking[:QUOTA[source]]) for source, ranking in result.rankings.items()
                              if source in QUOTA},
            catalog_mode="ELIGIBLE_CATALOG" if request.catalog is not None else "LEGACY_CANDIDATES",
        )


def best_matches(rows, values, limit):
    if len(values) > limit:
        boundary = np.partition(values, -limit)[-limit]
        above = np.flatnonzero(values > boundary)
        tied = np.flatnonzero(values == boundary)
        tied = tied[np.argsort(rows[tied])[:limit - len(above)]]
        indices = np.concatenate([above, tied])
        rows, values = rows[indices], values[indices]
    order = np.lexsort((rows, -values))
    return rows[order], values[order]


def repeat_order(profile, eligible):
    counts = Counter()
    latest = {}
    for day, items in profile.purchases.items():
        for item in items & eligible:
            counts[item] += 1
            latest.setdefault(item, day)
    return sorted(counts, key=lambda item: (-latest[item].toordinal(), -counts[item], item))[:QUOTA[REPEAT]]


def rank_items(result: Ranking, limit: int, omit=frozenset()):
    """Fuse ranks by article ID and renormalize only over available sources."""
    allowed = set(result.candidates)
    active = {
        source: weight for source, weight in result.weights.items() if source not in omit and weight > 0
        and not allowed.isdisjoint(result.rankings.get(source, ()))
    }
    total = sum(active.values())
    normalized = {source: value / total for source, value in active.items()}
    scores = defaultdict(float)
    best = {}
    for source, weight in normalized.items():
        for rank, item in enumerate(result.rankings[source], start=1):
            if item in allowed:
                contribution = weight / (RANK_OFFSET + rank)
                scores[item] += contribution
                if item not in best or contribution > best[item][0]:
                    best[item] = (contribution, source)
    ranked = sorted(scores, key=lambda item: (-scores[item], item))
    products = take_unique(chain(ranked, result.candidates), limit)
    return [RankedItem(product_id=item, score=scores.get(item, 0), reason_code=best.get(item, (0, POPULAR))[1])
            for item in products], normalized
