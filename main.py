"""Serve the web storefront and its /api/v1 API on one HTTP origin."""
import argparse
import hashlib
from http.client import HTTPConnection, HTTPException
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import re
import socket
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from urllib.parse import urlsplit
import webbrowser

ROOT = Path(__file__).resolve().parent
API_PATH = "/api/v1"
DEMO_SOURCE = ROOT / "frontend/src/main/java/group3/web/demo.java"
WEB_JAR = ROOT / "frontend/target/fashion-store-web.jar"
WINDOWS = os.name == "nt"
RECOMMENDATION = ROOT / "deployment" / "recommendation"


def load_settings(env, path):
    """Read local key=value settings without executing shell code or overriding exports."""
    if not path.is_file():
        return
    for number, line in enumerate(path.read_text(encoding="utf-8-sig").splitlines(), 1):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("export "):
            line = line[7:].strip()
        key, sep, value = line.partition("=")
        key, value = key.strip(), value.strip()
        if not sep or not re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*", key):
            raise ValueError(f"Invalid setting at {path.name} line {number}")
        if len(value) >= 2 and value[0] in ("'", '"') and value[-1] == value[0]:
            value = value[1:-1]
        if key.startswith(("FASHION_", "DB_", "RECOMMENDATION_", "SESSION_COOKIE_")):
            env.setdefault(key, value)


def recommendation_build_id():
    digest = hashlib.sha256()
    for name in ("Dockerfile", "compose.yaml", "requirements-serve.txt",
                 "fashion-recommendation-service.zip", "hm-cohort-tuned-release.zip"):
        digest.update(hashlib.sha256((RECOMMENDATION / name).read_bytes()).digest())
    return digest.hexdigest()


def current_service(health_url, build_id):
    try:
        with urllib.request.urlopen(health_url, timeout=3) as response:
            data = json.load(response)
        if isinstance(data, dict) and data.get("status") == "UP" and data.get("build_id") == build_id:
            return data["version"]
    except (OSError, HTTPException, KeyError, ValueError):
        pass
    return None


def connect_recommendation(env):
    provider = env.setdefault("FASHION_RECOMMENDATION_PROVIDER", "http").strip().lower()
    if provider == "rules":
        print("Recommendation: built-in rules", flush=True)
        return
    if provider != "http":
        raise ValueError("FASHION_RECOMMENDATION_PROVIDER must be http or rules")
    host = env.get("RECOMMENDATION_BIND_IP") or "127.0.0.1"
    port = env.get("RECOMMENDATION_PORT") or "8001"
    address = "127.0.0.1" if host == "0.0.0.0" else host
    endpoint = env.setdefault("FASHION_RECOMMENDATION_URL", f"http://{address}:{port}/v1/recommendations")
    url = urlsplit(endpoint)
    if url.scheme not in ("http", "https") or not url.hostname:
        raise ValueError("Invalid FASHION_RECOMMENDATION_URL")
    mode = env.get("RECOMMENDATION_MANAGED", "auto").strip().lower()
    if mode not in ("auto", "true", "false"):
        raise ValueError("RECOMMENDATION_MANAGED must be auto, true or false")
    hosts = {"localhost", "127.0.0.1"} if address in {"localhost", "127.0.0.1"} else {address}
    local = (url.hostname in hosts and url.scheme == "http"
             and url.path == "/v1/recommendations" and url.port == int(port))
    if mode == "false" or (mode == "auto" and not local):
        print("Recommendation: using configured HTTP service", flush=True)
        return
    if not local:
        raise ValueError("Managed recommendation URL must match RECOMMENDATION_BIND_IP and RECOMMENDATION_PORT")
    health = f"http://{url.netloc}/health"
    build_id = recommendation_build_id()
    version = current_service(health, build_id)
    if not version:
        print("Starting or updating the local recommendation service...", flush=True)
        # Use only the model project. Never start/recreate the database or its volumes here.
        subprocess.run(["docker", "compose", "-f", str(RECOMMENDATION / "compose.yaml"),
                        "up", "-d", "--build", "--wait", "recommendation"],
                       cwd=RECOMMENDATION, env={**env, "RECOMMENDATION_BUILD_ID": build_id}, check=True)
        version = current_service(health, build_id)
        if not version:
            raise RuntimeError("Recommendation health check failed or the running bundle is out of date")
    print(f"Recommendation: {version} ready", flush=True)


class StorefrontHandler(BaseHTTPRequestHandler):
    """Forward browser pages, form posts and REST requests to the Java application."""

    def handle(self):
        try:
            super().handle()
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
            # The browser or reverse proxy cancelled this request. Do not send another response.
            self.close_connection = True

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
        body = self.rfile.read(length) if length else None
        if length and len(body) != length:
            self.close_connection = True
            return
        upstream = HTTPConnection("127.0.0.1", self.server.backend_port, timeout=60)
        try:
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
                while True:
                    try:
                        chunk = response.read(64 * 1024)
                    except (OSError, HTTPException) as error:
                        # Headers have already been sent. An upstream failure must stay visible.
                        self.log_error("Store API response interrupted: %s", error)
                        self.close_connection = True
                        return
                    if not chunk:
                        if response.length:
                            self.log_error("Store API response missing %d bytes", response.length)
                            self.close_connection = True
                        break
                    self.wfile.write(chunk)
        finally:
            response.close()
            upstream.close()

    do_GET = do_HEAD = do_POST = do_PUT = do_PATCH = do_DELETE = do_OPTIONS = forward_request


def wait_for_store(server, origin, backend_port):
    deadline = time.monotonic() + 300
    while server.poll() is None and time.monotonic() < deadline:
        try:
            with socket.create_connection(("127.0.0.1", backend_port), timeout=1):
                pass
            with urllib.request.urlopen(origin + API_PATH + "/catalog/articles?limit=1", timeout=2) as response:
                catalog_ready = isinstance(json.load(response).get("items"), list)
            with urllib.request.urlopen(origin + "/", timeout=15) as response:
                if catalog_ready and response.headers.get_content_type() == "text/html":
                    # Closing after headers alone can interrupt the gateway's first page write.
                    response.read()
                    return
        except (OSError, HTTPException, ValueError, urllib.error.URLError):
            pass
        time.sleep(.4)
    raise RuntimeError("The storefront or catalog API did not become ready. See the backend output above.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--no-browser", action="store_true")
    parser.add_argument("--port", type=int, help="Storefront port (default: 8080).")
    parser.add_argument("--lan", action="store_true",
                        help="Allow connections from other devices (LAN or Tailscale).")
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--local-demo", action="store_true",
                        help="Start the in-memory storefront with sample products.")
    modes.add_argument("--recommendation-only", action="store_true",
                        help="Update just the local recommendation container and exit.")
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
    load_settings(env, ROOT / ".env")
    if args.recommendation_only:
        env["RECOMMENDATION_MANAGED"] = "true"
        env["FASHION_RECOMMENDATION_PROVIDER"] = "http"
        connect_recommendation(env)
        return 0
    if not env.get("DB_URL") or not env.get("DB_USER"):
        raise ValueError("Set DB_URL and DB_USER in the environment or .env (see .env.example), or use --local-demo.")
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
        connect_recommendation(env)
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
