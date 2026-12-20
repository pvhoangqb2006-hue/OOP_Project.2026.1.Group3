"""Style-aware candidate retrieval and presentation for the storefront's personalized rail."""

from collections import Counter, defaultdict
from itertools import chain, islice, zip_longest

import numpy as np

from .contract import RankedItem
from .hybrid import Eligibility, take_unique


def interleave(groups):
    for row in zip_longest(*groups):
        yield from (item for item in row if item is not None)


class Discovery:
    def __init__(self, ids, models):
        self.ids = ids
        self.rows = {}
        self.types = {}
        self.families = defaultdict(list)
        # The H&M artifact encodes product type as a sparse categorical feature.
        # Build the index once, independent of the current stock/catalog cache.
        columns = [(i, tag) for i, tag in enumerate(models.vocabulary.categories)
                   if tag.startswith("product_type_no=")]
        matrix = models.content.tocsc()
        for col, tag in columns:
            rows = matrix.indices[matrix.indptr[col]:matrix.indptr[col + 1]].copy()
            self.rows[tag] = rows
            for row in rows:
                self.types[ids[row]] = tag
        for row, product in enumerate(ids):
            self.families[self.family(product)].append(row)

    def family(self, product):
        # H&M article_id = seven-digit product_code + three-digit colour/variant.
        # Native catalog items and synthetic IDs have no H&M family.
        if product in self.types and product[:7] != "0000000":
            return product[:7]
        return product

    def unseen(self, eligible, activity):
        known = eligible.known.copy()
        excluded = set(activity)
        for product in activity:
            for row in self.families.get(self.family(product), ()):
                known[row] = False
                excluded.add(self.ids[row])
        return Eligibility(eligible.product_ids - excluded, known, int(known.sum()))

    def neighbors(self, ranker, activity, eligible, quota):
        """Retrieve individually before fusion so a dense category cannot fill the quota."""
        groups = []
        for product in activity:
            tag = self.types.get(product)
            if tag is None:
                continue
            rows = self.rows[tag]
            rows = rows[eligible.known[rows]]
            if not len(rows):
                continue
            features = ranker.models.content
            scores = (features[rows] @ features[ranker.index[product]].T).toarray().ravel()
            # Stable ties follow the sorted article IDs in the artifact.
            order = np.argsort(-scores, kind="stable")
            choices = {}
            for i in order:
                if scores[i] <= ranker.scoring["content_min_positive"]:
                    break
                item = self.ids[rows[i]]
                choices.setdefault(self.family(item), item)
                if len(choices) == quota:
                    break
            if choices:
                groups.append(list(choices.values()))
        return take_unique(interleave(groups), quota)

    def arrange(self, ranked, activity, limit, offset, single_slots=2):
        """Rotate interested types in the first eight slots, then resume fused order."""
        styles = {}
        for item in ranked:
            styles.setdefault(self.family(item.product_id), item)
        groups = {self.types[p]: [] for p in activity if p in self.types}
        for item in styles.values():
            tag = self.types.get(item.product_id)
            if tag in groups:
                groups[tag].append(item)
        active = [group for group in groups.values() if group]
        if not active:
            return list(styles.values())[:limit]
        # With three types the cap is three each, with two types it is four.
        cap = single_slots if len(active) == 1 else (8 + len(active) - 1) // len(active)
        first = list(interleave(group[:cap] for group in active))[:8]
        chosen = {item.product_id for item in first}
        # If one group runs short, prefer other available types before relaxing the cap.
        if len(active) > 1 and len(first) < 8:
            counts = Counter(self.types[item.product_id] for item in first)
            for item in styles.values():
                tag = self.types.get(item.product_id)
                if item.product_id not in chosen and counts[tag] < cap:
                    first.append(item)
                    chosen.add(item.product_id)
                    counts[tag] += 1
                    if len(first) == 8:
                        break
        rest = (item for item in styles.values() if item.product_id not in chosen)
        # Java sorts by descending score. Publish the final constrained rank as a score.
        return [RankedItem(product_id=item.product_id, reason_code=item.reason_code, score=1 / (offset + rank))
                for rank, item in enumerate(islice(chain(first, rest), limit), 1)]
