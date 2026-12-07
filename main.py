"""Launch the browser storefront and Spring Boot API with PostgreSQL."""
import argparse
import json
import os
from pathlib import Path
import re
import secrets
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request
import webbrowser

ROOT = Path(__file__).resolve().parent
WINDOWS = os.name == "nt"


def validate_database(env, local_demo):
    if local_demo:
        if env.get("DB_URL"):
            raise ValueError("Unset DB_URL before using --local-demo.")
        return
    if not env.get("DB_URL") or not env.get("DB_USER"):
        raise ValueError(
            "Set DB_URL and DB_USER for your PostgreSQL server. "
            "Use --local-demo to start the sample database explicitly."
        )


def prepare_local_demo(env):
    password_file = ROOT / ".env.fashion-local"
    if not password_file.exists():
        with open(password_file, "x", encoding="ascii", opener=lambda path, flags: os.open(path, flags, 0o600)) as output:
            output.write(secrets.token_urlsafe(32))
    password = password_file.read_text(encoding="ascii").strip()
    port = int(env.get("FASHION_DB_PORT", "55432"))
    docker_env = dict(env, FASHION_LOCAL_DB_PASSWORD=password)
    subprocess.run(["docker", "compose", "up", "-d", "--wait", "database"],
                   cwd=ROOT, env=docker_env, check=True)
    # PostgreSQL's initialization scripts only run when the volume is empty.
    seed_path = ROOT / "database" / "seed" / "local-storefront.sql"
    with seed_path.open("rb") as seed:
        subprocess.run(["docker", "compose", "exec", "-T", "database",
                        "psql", "-X", "-v", "ON_ERROR_STOP=1", "-U", "fashion_local",
                        "-d", "fashion_store"],
                       cwd=ROOT, env=docker_env, stdin=seed, check=True)
    env.update(DB_URL=f"jdbc:postgresql://127.0.0.1:{port}/fashion_store",
               DB_USER="fashion_local", DB_PASSWORD=password)
    env.setdefault("FASHION_CATALOG_IMPORT_LIMIT", "100")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--no-browser", action="store_true")
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--local-demo", action="store_true",
                        help="Start the local Docker database with sample products.")
    args = parser.parse_args()
    env = os.environ.copy()
    validate_database(env, args.local_demo)
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", args.port))
        port = probe.getsockname()[1]
    if args.local_demo:
        prepare_local_demo(env)
    wrapper = ROOT / "backend" / ("mvnw.cmd" if WINDOWS else "mvnw")
    subprocess.run([str(wrapper), "-ntp", "-f", "backend/pom.xml", "-DskipTests", "package"],
                   cwd=ROOT, check=True)
    jars = list((ROOT / "backend/target").glob("backend-*.jar"))
    if len(jars) != 1:
        raise ValueError("Expected one backend application JAR. Clean backend/target and rebuild.")
    settings = subprocess.check_output(["java", "-XshowSettings:properties", "-version"],
                                       stderr=subprocess.STDOUT, text=True)
    java_home = re.search(r"^\s*java\.home = (.+)$", settings, re.M).group(1).strip()
    java = Path(java_home) / "bin" / ("java.exe" if WINDOWS else "java")
    url = f"http://127.0.0.1:{port}"
    server = subprocess.Popen([str(java), "-Duser.timezone=UTC", "-jar", str(jars[0]), "--spring.profiles.active=postgres",
                               "--server.address=127.0.0.1", f"--server.port={port}"], env=env, cwd=ROOT)
    try:
        deadline = time.monotonic() + 90
        while server.poll() is None and time.monotonic() < deadline:
            try:
                with urllib.request.urlopen(url + "/api/v1/catalog/articles?limit=1", timeout=2) as response:
                    if isinstance(json.load(response).get("items"), list):
                        break
            except (OSError, urllib.error.URLError):
                time.sleep(.4)
        else:
            raise RuntimeError("Backend did not become ready. See its output above.")
        print(f"Fashion Store: {url}  (Ctrl+C to stop)", flush=True)
        if not args.no_browser:
            webbrowser.open(url)
        return server.wait()
    finally:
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
