"""Measure the real Java -> Python -> PostgreSQL recommendation endpoint.

Run on the website host or another client with access to the website. No database
credentials or extra Python packages are required. Each call creates a normal
recommendation record through the existing HTTP API.
"""

import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import json
import math
from pathlib import Path
from statistics import median
from time import perf_counter
from urllib.parse import urlencode
from urllib.request import urlopen


MODEL_VERSION = "1.2.0+2bb50226691f"


def request(url, expected_version, limit, timeout):
    started = perf_counter()
    result = {"http_ok": False, "model_ok": False, "valid_items": False}
    try:
        with urlopen(url, timeout=timeout) as response:
            body = json.load(response)
            result["http_ok"] = response.status == 200
        articles = [item["article"] for item in body["items"]]
        ids = [article["article_id"] for article in articles]
        result.update(
            request_id=body["request_id"], model_version=body["model_version"],
            model_ok=body["model_version"] == expected_version,
            fallback=body["fallback"], fallback_reason=body.get("fallback_reason"),
            items=len(articles), valid_items=(len(ids) == limit and len(set(ids)) == len(ids)
                and all(article["purchasable"] for article in articles)),
        )
    except (OSError, ValueError, KeyError, TypeError) as error:
        result["error"] = str(error)
    result["latency_ms"] = round((perf_counter() - started) * 1000, 2)
    return result


def summarize(samples, concurrency, elapsed):
    latencies = sorted(sample["latency_ms"] for sample in samples)
    reasons = Counter(sample.get("fallback_reason") or "UNKNOWN" for sample in samples if sample.get("fallback"))
    return {
        "concurrency": concurrency,
        "requests": len(samples),
        "http_ok": sum(sample["http_ok"] for sample in samples),
        "model_ok": sum(sample["model_ok"] for sample in samples),
        "valid_items": sum(sample["valid_items"] for sample in samples),
        "fallbacks": sum(reasons.values()),
        "fallback_reasons": dict(reasons),
        "p50_ms": round(median(latencies), 2),
        "p95_ms": latencies[math.ceil(len(latencies) * 0.95) - 1],
        "max_ms": latencies[-1],
        "rps": round(len(samples) / elapsed, 2),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080", help="Origin of the Java storefront")
    parser.add_argument("--version", default=MODEL_VERSION, help="Expected model_version from Java")
    parser.add_argument("--samples", type=int, default=32, help="Measured requests per concurrency level")
    parser.add_argument("--concurrency", type=int, nargs="+", default=[1, 4, 8])
    parser.add_argument("--warmup", type=int, default=5)
    parser.add_argument("--limit", type=int, default=12)
    parser.add_argument("--timeout", type=float, default=15, help="Client request timeout in seconds")
    parser.add_argument("--output", type=Path, help="Save the summary and per-request observations as JSON")
    args = parser.parse_args()
    if (args.samples < 1 or args.warmup < 0 or not 1 <= args.limit <= 50 or args.timeout <= 0
            or any(level < 1 or level > args.samples for level in args.concurrency)):
        parser.error("Require positive samples and timeout, concurrency 1..samples, and limit 1..50.")

    url = args.base_url.rstrip("/") + "/api/v1/recommendations/home?" + urlencode({"limit": args.limit})

    def call():
        return request(url, args.version, args.limit, args.timeout)

    print(f"Testing {url}\nExpected version: {args.version}", flush=True)
    warmup = [call() for _ in range(args.warmup)]
    for index, sample in enumerate(warmup, 1):
        print(f"Warm-up {index}: {sample['latency_ms']} ms, {sample.get('model_version', sample.get('error'))}", flush=True)

    runs = []
    for concurrency in args.concurrency:
        start = perf_counter()
        with ThreadPoolExecutor(max_workers=concurrency) as executor:
            samples = list(executor.map(lambda _: call(), range(args.samples)))
        summary = summarize(samples, concurrency, perf_counter() - start)
        runs.append({"summary": summary, "samples": samples})
        print(json.dumps(summary, ensure_ascii=False), flush=True)

    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps({"url": url, "expected_version": args.version,
            "warmup": warmup, "runs": runs}, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(f"Saved {args.output}")

    for run in runs:
        stats = run["summary"]
        if stats["http_ok"] != args.samples or stats["model_ok"] != args.samples or stats["valid_items"] != args.samples:
            raise SystemExit("One or more requests had an HTTP error, wrong model version or invalid item count/stock.")


if __name__ == "__main__":
    main()
