"""Regression checks against the exact ZIP and trained weights shipped to Docker."""
from collections import Counter
from datetime import date
from io import BytesIO
from pathlib import Path
import sys
import unittest
from zipfile import ZipFile

from package_service import build

ROOT = Path(__file__).resolve().parent
BUNDLE = ROOT / "fashion-recommendation-service.zip"
sys.path.insert(0, str(BUNDLE))

from fashion_model.cohort import CohortRanker
from fashion_model.contract import Candidate, Interaction, RecommendationRequest, Signals
from fashion_model.release import load_release

BRA, PANTS, JACKET = "0153115043", "0403844001", "0176209023"
BLACK = "0153115019"
VISITS = [BRA, PANTS, JACKET]
DAY = date(2026, 12, 20)


class StorefrontTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.model = CohortRanker(load_release(ROOT / "hm-cohort-tuned-release.zip"))
        cls.policy = cls.model.discovery
        # Mirror CatalogDirectory's lowest article ID per H&M product code.
        cls.catalog = cls.model.eligibility_for(
            {p[:7]: p for p in reversed(cls.model.ids)}.values())

    def recommend(self, visits, kind="FAVORITE", placement="PERSONALIZED", catalog=None, limit=30):
        anchor = None
        if placement == "RELATED":
            anchor = Candidate(product_id=visits[-1], category_id="hm", brand="H&M", price=100, sold_count=0)
        events = [Interaction(product_id=p, day=DAY, kind=action)
                  for p in reversed(visits) for action in [kind, "VIEW"]]
        request = RecommendationRequest(
            request_id="test", placement=placement, anchor=anchor, candidates=[], limit=limit,
            recent_product_ids=list(reversed(visits)),
            signals=Signals(observed_on=DAY, interactions=events,
                            recent_activity={p: 100 for p in VISITS + [BLACK]}))
        result = self.model.recommend(request, catalog or self.catalog)
        self.assertFalse(result.fallback, result.fallback_reason)
        self.assertEqual(result.items, sorted(result.items, key=lambda i: -i.score))
        return result

    def test_bundle_matches_source(self):
        archive = BytesIO()
        build(archive)
        with ZipFile(archive) as expected, ZipFile(BUNDLE) as actual:
            self.assertEqual(actual.namelist(), expected.namelist())
            for name in expected.namelist():
                self.assertEqual(actual.read(name), expected.read(name))

    def test_three_styles_and_recency(self):
        for visits in [VISITS, VISITS[::-1], VISITS + [BLACK]]:
            for kind in ("CLICK", "FAVORITE"):
                with self.subTest(visits=visits, kind=kind):
                    result = self.recommend(visits, kind)
                    self.assertEqual(result.stage, "PERSONALIZED")
                    ids = [i.product_id for i in result.items]
                    self.assertEqual(len(ids), 30)
                    self.assertEqual(len(set(p[:7] for p in ids)), 30)
                    self.assertTrue({p[:7] for p in visits}.isdisjoint(p[:7] for p in ids))
                    types = [self.policy.types[p] for p in ids[:8]]
                    self.assertEqual(types[0], self.policy.types[visits[-1]])
                    self.assertEqual(set(types), {self.policy.types[p] for p in VISITS})
                    self.assertEqual(sorted(Counter(types).values()), [2, 3, 3])
                    self.assertEqual(self.recommend(visits, kind, limit=3).items, result.items[:3])

    def test_variants_and_small_catalog(self):
        self.assertEqual(self.recommend([]).stage, "COLD_START")
        self.assertEqual(self.recommend([BRA, BLACK, PANTS]).stage, "FIRST_INTERACTIONS")
        reduced = self.model.eligibility_for([BRA, BLACK, PANTS, JACKET])
        self.assertEqual([i.product_id for i in self.recommend([BRA, PANTS], catalog=reduced).items], [JACKET])
        self.assertEqual(self.recommend(VISITS, catalog=reduced).items, [])
        self.assertEqual(int(reduced.known.sum()), 4)

    def test_related_prioritizes_current_product(self):
        for count in (1, 2, 3):
            visits = VISITS[:count]
            result = self.recommend(visits, placement="RELATED")
            self.assertEqual(len(result.items), 30)
            self.assertEqual([self.policy.types[i.product_id] for i in result.items[:4]],
                             [self.policy.types[visits[-1]]] * 4)
            self.assertTrue({p[:7] for p in visits}.isdisjoint(i.product_id[:7] for i in result.items))

    def test_home_is_still_global(self):
        self.assertEqual(self.recommend([], placement="HOME").items,
                         self.recommend(VISITS, placement="HOME").items)


if __name__ == "__main__":
    unittest.main()
