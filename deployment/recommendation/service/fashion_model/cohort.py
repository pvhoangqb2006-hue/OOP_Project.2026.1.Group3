"""Online inference for the cohort policy selected by the Kaggle notebook."""

from collections import Counter
from datetime import datetime
from itertools import chain
from time import perf_counter

import numpy as np
from scipy import sparse
from sklearn.preprocessing import normalize

from .content import input_from_product
from .contract import Placement, RankedItem, RecommendationResponse, Stage
from .discovery import Discovery
from .hybrid import (CF, CONTENT, POPULAR, QUOTA, REPEAT, SEQUENCE, STORE_TIMEZONE,
                     HybridRanker, Ranking, best_matches, interaction_seeds, rank_items, take_unique)


class CohortRanker(HybridRanker):
    def __init__(self, release):
        super().__init__(release)
        policy = release.manifest["policy"]
        self.quotas = policy["retrieval_quotas"]
        self.budget = policy["candidate_budget"]
        self.offset = policy["rrf_offset"]
        self.min_days = policy["routing"]["hybrid_min_purchase_days"]
        self.window = policy["routing"]["history_window_days"]
        self.profile_config = policy["profile"]
        self.scoring = policy["scoring"]
        self.sequence_weight = policy["sequence_weight"]
        self.base_weights = policy["cohort_config"]["ranking"]["weights"]
        if (set(self.quotas) != {POPULAR, CONTENT, REPEAT, CF}
                or sum(self.quotas.values()) != self.budget or self.budget != 200
                or self.offset != 20 or policy["cohort_config"]["scoring"] != "pool"):
            raise ValueError("Unsupported cohort retrieval policy")
        recent = self.models.popularity_recent
        history = self.models.popularity_historical
        active = np.flatnonzero(history > 0)
        self.popular_rows = active[np.lexsort((active, -history[active], -recent[active]))]
        self.discovery = Discovery(self.ids, self.models)
        self.related_family = self.discovery.family

    def purchase_profile(self, request):
        signals = request.signals
        observed = signals.observed_on or datetime.now(STORE_TIMEZONE).date()
        baskets = {}
        for basket in signals.purchases:
            if basket.day <= observed:
                baskets.setdefault(basket.day, set()).update(basket.product_ids)
        latest = max(baskets, default=None)
        if signals.purchase_history is None:
            counts, last = Counter(), {}
            for day, items in sorted(baskets.items(), reverse=True):
                counts.update(items)
                for item in items:
                    last.setdefault(item, day)
        else:
            counts = {item.product_id: item.purchase_days for item in signals.purchase_history
                      if item.latest_day <= observed}
            last = {item.product_id: item.latest_day for item in signals.purchase_history
                    if item.latest_day <= observed}
        ordered = sorted(last, key=lambda item: (-last[item].toordinal(), -counts[item], item))
        days = signals.purchase_days_365
        if days is None:
            days = sum(0 <= (observed - day).days <= self.window for day in baskets)
        history = ordered[:self.profile_config["recent_unique_article_limit"]]
        seeds = {}
        if history:
            first = last[history[0]]
            seeds = {item: 1 / (1 + (first - last[item]).days / 14)
                     for item in history[:self.profile_config["content_seed_limit"]]}
        ready = (days >= self.min_days and latest is not None
                 and (observed - latest).days <= self.sequence_gap)
        basket = sorted(baskets.get(latest, ()))[:self.profile_config["basket_cap"]]
        return days, history, seeds, set(last), basket if ready else []

    def cohort_popularity(self, request, eligible):
        sales = request.signals.recent_sales
        activity = request.signals.recent_activity
        live = sorted((item for item in sales.keys() | activity.keys()
                       if item in eligible.product_ids and (sales.get(item, 0) or activity.get(item, 0))),
                      key=lambda item: (-sales.get(item, 0), -activity.get(item, 0), item))
        historical = (self.ids[row] for row in self.popular_rows if eligible.known[row])
        result = take_unique(chain(live, historical), self.budget)
        if len(result) < min(self.budget, len(eligible.product_ids)):
            result = take_unique(chain(result, (item.product_id for item in request.candidates
                                                if item.product_id in eligible.product_ids),
                                       sorted(eligible.product_ids)), self.budget)
        return result

    def content_scores(self, request, seeds, eligible):
        external_ids, inputs = [], []
        if request.catalog is not None:
            for item, metadata in request.catalog.metadata.items():
                if item not in self.index and (item in seeds or item in eligible.product_ids):
                    external_ids.append(item)
                    inputs.append(input_from_product(metadata))
        external = self.encoder.transform(inputs)
        external_index = {item: row for row, item in enumerate(external_ids)}
        vectors, weights = [], []
        for item, weight in seeds.items():
            if item in self.index:
                vectors.append(self.models.content[self.index[item]])
            elif item in external_index:
                vectors.append(external[external_index[item]])
            else:
                continue
            weights.append(weight)
        known_scores = np.zeros(len(self.ids), dtype=np.float32)
        if not vectors or not self.models.vocabulary.dimensions:
            return known_scores, {}
        query = normalize(sparse.csr_matrix(np.asarray(weights, dtype=np.float32)[None, :])
                          @ sparse.vstack(vectors, format="csr"))
        match = (query @ self.content_index).tocsr()
        valid = (match.data > self.scoring["content_min_positive"]) & eligible.known[match.indices]
        known_scores[match.indices[valid]] = match.data[valid]
        external_scores = {}
        if external_ids:
            match_external = (query @ external.T).tocoo()
            external_scores.update((external_ids[row], float(value)) for row, value in
                          zip(match_external.col, match_external.data)
                          if value > self.scoring["content_min_positive"]
                          and external_ids[row] in eligible.product_ids)
        return known_scores, external_scores

    def retrieve_content(self, known, external, seeds):
        valid = known > self.scoring["content_min_positive"]
        for item in seeds:
            row = self.index.get(item)
            if row is not None:
                valid[row] = False
        rows = np.flatnonzero(valid)
        rows, values = best_matches(rows, known[rows], self.quotas[CONTENT])
        choices = [(self.ids[row], float(value)) for row, value in zip(rows, values)]
        choices.extend((item, score) for item, score in external.items() if item not in seeds)
        choices.sort(key=lambda item: (-item[1], item[0]))
        return [item for item, _ in choices[:self.quotas[CONTENT]]]

    def rerank_content(self, known, external, allowed):
        choices = []
        for item in allowed:
            row = self.index.get(item)
            score = float(known[row]) if row is not None else external.get(item, 0)
            if score > self.scoring["content_min_positive"]:
                choices.append((item, score))
        return [item for item, _ in sorted(choices, key=lambda value: (-value[1], value[0]))]

    def content(self, request, profile, eligible):
        blended = super().content(request, profile, eligible)
        if request.placement != Placement.RELATED:
            return blended
        # Keep candidates for the open detail page even with a strong prior profile.
        anchor = self.discovery.neighbors(self, [request.anchor.product_id], eligible, 8)
        return take_unique(chain(anchor, blended), QUOTA[CONTENT])

    def rank_result(self, request, result):
        if request.placement != Placement.RELATED:
            return super().rank_result(request, result)
        ranked, weights = rank_items(result, self.budget)
        return self.discovery.arrange(ranked, [request.anchor.product_id], request.limit,
                                      self.offset, single_slots=4), weights

    def recommend(self, request, catalog_eligibility=None):
        if request.placement == Placement.CART:
            return super().recommend(request, catalog_eligibility)
        started = perf_counter()
        eligible = catalog_eligibility
        if eligible is None:
            eligible = self.eligibility_for(request.catalog.eligible_product_ids if request.catalog is not None
                                            else (item.product_id for item in request.candidates))
        if request.placement == Placement.RELATED:
            observed = request.signals.observed_on or datetime.now(STORE_TIMEZONE).date()
            recent = interaction_seeds(request, observed, self.discovery.family)
            eligible = self.discovery.unseen(eligible, [request.anchor.product_id, *recent])
            return super().recommend(request, eligible)
        days, history, seeds, seen, basket = self.purchase_profile(request)
        activity = {}
        discovery_catalog = eligible
        if request.placement == Placement.PERSONALIZED:
            observed = request.signals.observed_on or datetime.now(STORE_TIMEZONE).date()
            activity = interaction_seeds(request, observed, self.discovery.family)
            if activity:
                discovery_catalog = self.discovery.unseen(eligible, activity)
        # The first interacted article introduces content matches; additional articles increase their influence.
        activity_weight = min(0.8, 0.2 + 0.15 * len(activity)) if activity else 0.0
        if activity:
            purchase_weight = 1.0 - activity_weight if seeds else 0.0
            activity_seed_weight = activity_weight if seeds else 1.0
            purchase_total = sum(seeds.values())
            combined = {item: weight / purchase_total * purchase_weight for item, weight in seeds.items()}
            activity_total = sum(activity.values())
            for item, weight in activity.items():
                combined[item] = combined.get(item, 0.0) + activity_seed_weight * weight / activity_total
            seeds = combined
            seen = seen | set(activity)
        popular = self.cohort_popularity(request, discovery_catalog)
        # Paid articles still participate in repeat/sequence fusion. Exclude recently
        # viewed styles from display only after all purchase signals have been scored.
        repeat = [item for item in history if item in eligible.product_ids]
        stage = Stage.COLD_START
        rankings = {POPULAR: popular}
        unavailable = []
        if days < self.min_days and not activity:
            route = "popularity7" if days == 0 else "repeat_pop"
            stage = Stage.COLD_START if days == 0 else Stage.FIRST_INTERACTIONS
            pool = take_unique(chain(repeat if days else (), popular), self.budget)
            items = [RankedItem(product_id=item, score=1 / (self.offset + rank),
                                reason_code=REPEAT if days and item in repeat else POPULAR)
                     for rank, item in enumerate(pool[:request.limit], 1)]
            # Repeat + Popularity is an ordered list, so it has no fusion weights.
            weights = {} if days else {POPULAR: 1.0}
            if days:
                rankings[REPEAT] = repeat
        else:
            route = "hybrid"
            stage = Stage.PERSONALIZED if days >= self.min_days or len(activity) >= 3 else Stage.FIRST_INTERACTIONS
            known_scores, external_scores = self.content_scores(request, seeds, discovery_catalog)
            content = self.retrieve_content(known_scores, external_scores, seeds)
            if len(activity) > 1:
                quota = self.quotas[CONTENT]
                neighbors = self.discovery.neighbors(self, activity, discovery_catalog, quota)
                content = take_unique(chain(neighbors, content), quota)
            cf = []
            if len(seeds) >= self.scoring["cf_min_seeds"]:
                cf, _ = self.graph_order(self.models.collaborative, seeds, discovery_catalog.product_ids, seen)
            rankings.update({CONTENT: content, REPEAT: repeat, CF: cf[:self.quotas[CF]]})
            pool = take_unique(chain((item for source, quota in self.quotas.items()
                                      for item in rankings[source][:quota]), popular), self.budget)
            retrieval_counts = {source: min(len(rankings[source]), quota) for source, quota in self.quotas.items()}
            allowed = set(pool)
            rankings[CONTENT] = self.rerank_content(known_scores, external_scores, allowed)
            support = 0
            if len(seeds) >= self.scoring["cf_min_seeds"]:
                rankings[CF], support = self.graph_order(self.models.collaborative, seeds, allowed)
            cf_weight = self.cf_weight * min(1.0, support / self.scoring["cf_support_saturation"])
            if days < self.min_days:
                cf_weight *= activity_weight
            if basket:
                rankings[SEQUENCE], _ = self.graph_order(self.models.sequential, dict.fromkeys(basket, 1.0), allowed)
            seq_weight = self.sequence_weight if rankings.get(SEQUENCE) else 0.0
            if seq_weight:
                stage = Stage.NEXT_PURCHASE
            if days >= self.min_days:
                base = {POPULAR: self.base_weights["pop"], CONTENT: self.base_weights["content"],
                        REPEAT: self.base_weights["repeat"]}
            else:
                base = {POPULAR: self.base_weights["pop"], CONTENT: 0.0,
                        REPEAT: self.base_weights["repeat"] if days else 0.0}
            total = sum(base.values())
            base = {source: weight / total * (1.0 - activity_weight) for source, weight in base.items()}
            base[CONTENT] += activity_weight
            weights = {source: weight * (1 - cf_weight) * (1 - seq_weight)
                       for source, weight in base.items()}
            weights.update({CF: cf_weight * (1 - seq_weight), SEQUENCE: seq_weight})
            unavailable = [source for source, weight in weights.items() if weight and not rankings.get(source)]
            result = Ranking(stage, pool, rankings, weights, unavailable, eligible)
            items, weights = rank_items(result, self.budget if activity else request.limit)
            if activity:
                items = [item for item in items if item.product_id in discovery_catalog.product_ids]
                items = self.discovery.arrange(items, activity, request.limit, self.offset)
        if route != "hybrid":
            repeated = len(set(pool) & set(repeat)) if days else 0
            retrieval_counts = {POPULAR: len(pool) - repeated}
            if days:
                retrieval_counts[REPEAT] = repeated
        return RecommendationResponse(
            version=self.release.version, items=items, fallback=False,
            processing_ms=int((perf_counter() - started) * 1000), request_id=request.request_id,
            artifact_version=self.release.manifest["release"], stage=stage, weights=weights,
            unavailable_sources=unavailable, catalog_matches=eligible.matches,
            eligible_count=len(eligible.product_ids), candidate_count=len(pool), retrieval_counts=retrieval_counts,
            catalog_mode="ELIGIBLE_CATALOG" if request.catalog is not None else "LEGACY_CANDIDATES",
            policy_route=route,
        )
