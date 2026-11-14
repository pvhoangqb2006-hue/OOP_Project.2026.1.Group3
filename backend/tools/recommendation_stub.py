"""Dịch vụ gợi ý giả lập theo hợp đồng HTTP/JSON v1 mà backend Java gọi khi chạy với
fashion.recommendation.provider=http.

Chỉ dùng thư viện chuẩn của Python 3.9 trở lên. Chạy:

    python tools/recommendation_stub.py --port 8001

Các tùy chọn --delay-ms, --contract-version và --fail giúp thử phương án dự phòng của backend
(TIMEOUT, INCOMPATIBLE_VERSION, UNAVAILABLE). Đây không phải mô hình gợi ý thật.
"""

import argparse
import json
import math
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

# Kích thước request tối đa được đọc, tính bằng byte.
MAX_BODY_BYTES = 1024 * 1024
# Số sản phẩm tối đa một lần gợi ý.
MAX_LIMIT = 50


def score(request, candidate):
    """Chấm điểm một ứng viên, trả (điểm, mã lý do)."""
    anchor = request.get("anchor") or {}
    together = request.get("bought_together") or {}
    preferred_categories = set(request.get("preferred_category_ids") or [])
    preferred_brands = {b.lower() for b in request.get("preferred_brands") or []}
    recent = set(request.get("recent_product_ids") or [])

    reasons = {"POPULAR": math.log1p(max(0, candidate.get("sold_count", 0))) * 0.5}
    if anchor:
        reasons["BOUGHT_TOGETHER"] = 4.0 * together.get(candidate["product_id"], 0)
        if candidate.get("category_id") == anchor.get("category_id"):
            reasons["SIMILAR_CATEGORY"] = 3.0
        if str(candidate.get("brand", "")).lower() == str(anchor.get("brand", "")).lower():
            reasons["SAME_BRAND"] = 2.0
    interest = 0.0
    if candidate.get("category_id") in preferred_categories:
        interest += 2.5
    if str(candidate.get("brand", "")).lower() in preferred_brands:
        interest += 1.5
    reasons["MATCHES_INTEREST"] = interest

    total = sum(reasons.values())
    if candidate["product_id"] in recent:
        total -= 0.5
    best = max(reasons, key=lambda code: (reasons[code], code == "POPULAR"))
    return round(total, 4), best


def recommend(request):
    """Xếp hạng các ứng viên backend gửi sang và trả tối đa limit sản phẩm."""
    limit = request.get("limit")
    candidates = request.get("candidates")
    if not isinstance(limit, int) or not 1 <= limit <= MAX_LIMIT or not isinstance(candidates, list):
        raise ValueError("invalid request")
    ranked = []
    for candidate in candidates:
        if not isinstance(candidate, dict) or not isinstance(candidate.get("product_id"), str):
            raise ValueError("invalid candidate")
        value, reason = score(request, candidate)
        ranked.append((-value, candidate["product_id"], reason))
    ranked.sort()
    return [
        {"product_id": product_id, "score": -negative, "reason_code": reason}
        for negative, product_id, reason in ranked[:limit]
    ]


def handler_for(options):
    """Tạo lớp xử lý HTTP dùng các tùy chọn dòng lệnh."""

    class Handler(BaseHTTPRequestHandler):
        """Xử lý POST /v1/recommendations và GET /health."""

        protocol_version = "HTTP/1.1"

        def do_GET(self):
            if self.path == "/health":
                self.reply(200, {"status": "UP", "version": options.contract_version})
            else:
                self.reply(404, {"error": "NOT_FOUND"})

        def do_POST(self):
            if self.path != "/v1/recommendations":
                self.reply(404, {"error": "NOT_FOUND"})
                return
            started = time.monotonic()
            length = int(self.headers.get("Content-Length") or 0)
            if length <= 0 or length > MAX_BODY_BYTES:
                self.reply(413 if length > MAX_BODY_BYTES else 400, {"error": "INVALID_BODY"})
                return
            try:
                request = json.loads(self.rfile.read(length).decode("utf-8"))
                if not isinstance(request, dict):
                    raise ValueError("body must be an object")
                items = recommend(request)
            except (ValueError, KeyError, TypeError):
                self.reply(400, {"error": "INVALID_REQUEST"})
                return
            if options.delay_ms > 0:
                time.sleep(options.delay_ms / 1000)
            if options.fail:
                self.reply(500, {"error": "SIMULATED_FAILURE"})
                return
            self.reply(
                200,
                {
                    "version": options.contract_version,
                    "items": items,
                    "fallback": False,
                    "processing_ms": int((time.monotonic() - started) * 1000),
                },
            )

        def reply(self, status, body):
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            try:
                self.send_response(status)
                self.send_header("Content-Type", "application/json; charset=utf-8")
                self.send_header("Content-Length", str(len(data)))
                request_id = self.headers.get("X-Request-Id")
                if request_id:
                    self.send_header("X-Request-Id", request_id)
                self.end_headers()
                self.wfile.write(data)
            except (BrokenPipeError, ConnectionResetError):
                # Backend đã hết thời gian chờ và đóng kết nối; không còn ai nhận phản hồi.
                self.close_connection = True

        def log_message(self, format, *args):
            if not options.quiet:
                super().log_message(format, *args)

    return Handler


def main():
    """Đọc tùy chọn và chạy server tới khi nhấn Ctrl+C."""
    parser = argparse.ArgumentParser(description="Dịch vụ gợi ý giả lập theo hợp đồng v1")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8001)
    parser.add_argument("--delay-ms", type=int, default=0, help="chờ thêm trước khi trả lời")
    parser.add_argument("--contract-version", default="1.0.0", help="phiên bản trả về trong phản hồi")
    parser.add_argument("--fail", action="store_true", help="luôn trả HTTP 500")
    parser.add_argument("--quiet", action="store_true", help="không in log từng yêu cầu")
    options = parser.parse_args()
    server = ThreadingHTTPServer((options.host, options.port), handler_for(options))
    print(f"Recommendation stub v{options.contract_version} tại http://{options.host}:{options.port}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
