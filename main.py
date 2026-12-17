"""Serve the web storefront and its /api/v1 API on one HTTP origin."""
import argparse
from http.client import HTTPConnection, HTTPException
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
import webbrowser

ROOT = Path(__file__).resolve().parent
API_PATH = "/api/v1"
DEMO_SOURCE = ROOT / "frontend/src/main/java/group3/web/demo.java"
WEB_JAR = ROOT / "frontend/target/fashion-store-web.jar"
WINDOWS = os.name == "nt"


class StorefrontHandler(BaseHTTPRequestHandler):
    """Forward browser pages, form posts and REST requests to the Java application."""

    def forward_request(self):
        if self.headers.get("Transfer-Encoding"):
            self.send_error(411, "Supply Content-Length for API requests")
            return
        try:
            length = int(self.headers.get("Content-Length", 0))
            if length < 0:
                raise ValueError
        except ValueError:
            self.send_error(400, "Invalid Content-Length")
            return
        # Preserve Host and Origin together so Spring evaluates same-origin and
        # cross-origin requests as they arrived at the browser-facing port.
        headers = {name: self.headers[name] for name in (
            "Host", "Origin", "Accept", "Content-Type", "Cookie", "Authorization",
            "If-Match", "If-None-Match", "Idempotency-Key", "X-CSRF-TOKEN",
            "X-Request-Id", "Access-Control-Request-Method", "Access-Control-Request-Headers",
        ) if name in self.headers}
        upstream = HTTPConnection("127.0.0.1", self.server.backend_port, timeout=60)
        try:
            body = self.rfile.read(length) if length else None
            upstream.request(self.command, self.path, body=body, headers=headers)
            response = upstream.getresponse()
        except (OSError, HTTPException):
            upstream.close()
            self.send_error(502, "Store API unavailable")
            return

        try:
            self.send_response_only(response.status, response.reason)
            # HTTPConnection decodes chunk framing. HTTP/1.0 closes the client
            # connection after each response. Keep separate Set-Cookie headers.
            excluded = {"connection", "keep-alive", "transfer-encoding", "trailer", "upgrade"}
            excluded.update(value.strip().lower() for value in response.getheader("Connection", "").split(","))
            for name, value in response.getheaders():
                if name.lower() not in excluded:
                    self.send_header(name, value)
            self.end_headers()
            if self.command != "HEAD":
                shutil.copyfileobj(response, self.wfile)
        finally:
            upstream.close()

    do_GET = do_HEAD = do_POST = do_PUT = do_PATCH = do_DELETE = do_OPTIONS = forward_request


def wait_for_store(server, origin, backend_port):
    deadline = time.monotonic() + 90
    while server.poll() is None and time.monotonic() < deadline:
        try:
            with socket.create_connection(("127.0.0.1", backend_port), timeout=1):
                pass
            with urllib.request.urlopen(origin + API_PATH + "/catalog/articles?limit=1", timeout=2) as response:
                catalog_ready = isinstance(json.load(response).get("items"), list)
            with urllib.request.urlopen(origin + "/", timeout=2) as response:
                if catalog_ready and response.headers.get_content_type() == "text/html":
                    return
        except (OSError, ValueError, urllib.error.URLError):
            pass
        time.sleep(.4)
    raise RuntimeError("The storefront or catalog API did not become ready. See the backend output above.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--no-browser", action="store_true")
    parser.add_argument("--port", type=int, help="Storefront port (default: 8080).")
    parser.add_argument("--lan", action="store_true",
                        help="Allow connections from other devices (LAN or Tailscale).")
    parser.add_argument("--local-demo", action="store_true",
                        help="Start the in-memory storefront with sample products.")
    args = parser.parse_args()
    env = os.environ.copy()
    if args.local_demo:
        command = ["java", str(DEMO_SOURCE)]
        if args.port is not None:
            command.extend(["--port", str(args.port)])
        if args.no_browser:
            command.append("--no-browser")
        if args.lan:
            command.append("--lan")
        return subprocess.call(command, cwd=ROOT)
    if not env.get("DB_URL") or not env.get("DB_USER"):
        raise ValueError("Set DB_URL and DB_USER, or run python main.py --local-demo for in-memory demo data.")
    wrapper = ROOT / "backend" / ("mvnw.cmd" if WINDOWS else "mvnw")
    subprocess.run([str(wrapper), "-ntp", "-pl", "frontend", "-am", "-DskipTests", "package"],
                   cwd=ROOT, check=True)
    if not WEB_JAR.is_file():
        raise ValueError(f"Missing web application JAR: {WEB_JAR}")
    settings = subprocess.check_output(["java", "-XshowSettings:properties", "-version"],
                                       stderr=subprocess.STDOUT, text=True)
    java_home = re.search(r"^\s*java\.home = (.+)$", settings, re.M).group(1).strip()
    java = Path(java_home) / "bin" / ("java.exe" if WINDOWS else "java")
    port = 8080 if args.port is None else args.port
    bind_host = "0.0.0.0" if args.lan else "127.0.0.1"
    with ThreadingHTTPServer((bind_host, port), StorefrontHandler) as gateway:
        with socket.socket() as probe:
            probe.bind(("127.0.0.1", 0))
            gateway.backend_port = probe.getsockname()[1]
        url = f"http://127.0.0.1:{gateway.server_port}"
        server = subprocess.Popen([
            str(java), "-Duser.timezone=UTC", "-jar", str(WEB_JAR),
            "--spring.profiles.active=postgres", "--server.address=127.0.0.1",
            f"--server.port={gateway.backend_port}",
        ], env=env, cwd=ROOT)
        thread = threading.Thread(target=gateway.serve_forever, daemon=True)
        thread.start()
        try:
            wait_for_store(server, url, gateway.backend_port)
            print(f"Fashion Store: {url}  (Ctrl+C to stop)", flush=True)
            if args.lan:
                print(f"LAN/Tailscale: http://<host-ip>:{gateway.server_port}/", flush=True)
            print(f"Store API: {url}{API_PATH}  (contract: {url}/openapi.yaml)", flush=True)
            if not args.no_browser:
                webbrowser.open(url)
            return server.wait()
        finally:
            gateway.shutdown()
            if server.poll() is None:
                server.terminate()
                server.wait()


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        pass
    except (OSError, ValueError, RuntimeError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
