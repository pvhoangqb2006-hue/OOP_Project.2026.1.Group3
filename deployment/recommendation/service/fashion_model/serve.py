"""Serve the trained recommendation release over the backend's HTTP API."""

import argparse
import json
import os
from collections import OrderedDict
from pathlib import Path
from threading import Lock

import uvicorn
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from .contract import RecommendationRequest, RecommendationResponse
from .cohort import CohortRanker
from .hybrid import HybridRanker
from .release import Release, load_release


def create_app(release: Release) -> FastAPI:
    algorithm = release.manifest["policy"].get("algorithm")
    ranker = CohortRanker(release) if algorithm == "cohort_tuned_full_pool_v1" else HybridRanker(release)
    app = FastAPI(title="Fashion Store Recommendation Service", version=release.version)
    catalogs = OrderedDict()
    catalog_lock = Lock()

    @app.exception_handler(RequestValidationError)
    async def unprocessable(_request: Request, _error: RequestValidationError):
        return JSONResponse(status_code=422, content={"error": "INVALID_REQUEST"})

    @app.get("/health")
    def health():
        return {
            "status": "UP", "build_id": os.getenv("RECOMMENDATION_BUILD_ID"),
            "version": release.version, "release": release.manifest["release"],
            "article_count": release.manifest["article_count"],
            "cutoff": release.manifest["training_cutoff_exclusive"],
            "algorithm": algorithm or "hybrid_v2",
        }

    @app.post("/v1/recommendations", response_model=RecommendationResponse)
    def recommendations(request: RecommendationRequest):
        key = request.catalog_ref or request.catalog_key
        eligibility = None
        if request.catalog_ref is not None:
            with catalog_lock:
                cached = catalogs.get(key)
                if cached is not None:
                    catalogs.move_to_end(key)
            if cached is None:
                return JSONResponse(status_code=409, content={"error": "UNKNOWN_CATALOG"})
            catalog, eligibility = cached
            request = request.model_copy(update={"catalog": catalog})
        elif request.catalog_key is not None:
            eligibility = ranker.eligibility_for(request.catalog.eligible_product_ids)
            with catalog_lock:
                catalogs[key] = (request.catalog, eligibility)
                catalogs.move_to_end(key)
                while len(catalogs) > 4:
                    catalogs.popitem(last=False)
        result = ranker.recommend(request, eligibility)
        result.catalog_cache_key = key
        return result

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--release", type=Path, required=True)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8001)
    parser.add_argument("--check", action="store_true", help="Verify the package and print its manifest")
    args = parser.parse_args()
    release = load_release(args.release)
    if args.check:
        print(json.dumps(release.manifest, indent=2, ensure_ascii=False))
        return
    uvicorn.run(create_app(release), host=args.host, port=args.port)


if __name__ == "__main__":
    main()
