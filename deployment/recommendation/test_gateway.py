"""Exercise the gateway with real sockets, including a client that leaves mid-response."""
from http.client import HTTPConnection, IncompleteRead
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
import sys
from threading import Event, Thread
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
import main


class GatewayTests(unittest.TestCase):
    def setUp(self):
        release = Event()
        self.release = release
        homepage_sent = self.homepage_sent = Event()

        class Backend(BaseHTTPRequestHandler):
            def do_GET(self):
                if self.path == "/cancel":
                    body = b"x" * (8 * 1024 * 1024)
                elif self.path == "/":
                    body = b"<html>" + b" " * (8 * 1024 * 1024) + b"</html>"
                else:
                    body = b'{"items":[]}'
                self.send_response(200)
                self.send_header("Content-Type", "text/html" if self.path == "/" else "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                if self.path == "/truncated":
                    self.wfile.write(body[:2])
                    return
                if self.path == "/cancel":
                    release.wait(5)
                try:
                    self.connection.settimeout(3)
                    self.wfile.write(body)
                    if self.path == "/":
                        homepage_sent.set()
                except (ConnectionError, TimeoutError):
                    pass  # The gateway stops reading when its client leaves.

            def log_message(self, *args):
                pass

        self.backend = self.serve(Backend)
        self.gateway = self.serve(main.StorefrontHandler)
        self.gateway.backend_port = self.backend.server_port
        self.errors = []
        self.gateway.handle_error = lambda *_: self.errors.append(str(sys.exc_info()[1]))
        self.addCleanup(release.set)

    def serve(self, handler):
        server = HTTPServer(("127.0.0.1", 0), handler)
        thread = Thread(target=server.serve_forever, args=(0.02,), daemon=True)
        thread.start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        return server

    def get(self, path):
        conn = HTTPConnection("127.0.0.1", self.gateway.server_port, timeout=5)
        self.addCleanup(conn.close)
        conn.request("GET", path)
        return conn.getresponse()

    def assert_healthy(self):
        # The single-threaded test gateway completes the previous handler before this GET.
        with self.get("/next") as response:
            self.assertEqual(response.status, 200)
            self.assertEqual(response.read(), b'{"items":[]}')
        self.assertEqual(self.errors, [])

    def test_client_cancels_after_headers(self):
        response = self.get("/cancel")
        response.close()
        self.release.set()
        self.assert_healthy()

    def test_startup_probe_consumes_large_homepage(self):
        origin = f"http://127.0.0.1:{self.gateway.server_port}"
        main.wait_for_store(Mock(**{"poll.return_value": None}), origin, self.backend.server_port)
        self.assert_healthy()
        self.assertTrue(self.homepage_sent.is_set())

    def test_unreachable_backend_returns_bad_gateway(self):
        self.backend.shutdown()
        self.backend.server_close()
        with self.get("/") as response:
            self.assertEqual(response.status, 502)
            self.assertIn(b"Store API unavailable", response.read())

    def test_truncated_backend_response_is_logged(self):
        with patch.object(main.StorefrontHandler, "log_error") as log:
            with self.get("/truncated") as response:
                with self.assertRaises(IncompleteRead):
                    response.read()
            self.assert_healthy()
            log.assert_called_once_with("Store API response missing %d bytes", 10)


if __name__ == "__main__":
    unittest.main()
