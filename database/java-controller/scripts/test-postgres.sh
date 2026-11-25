#!/usr/bin/env bash
# Build and exercise the HTTP API against a disposable PostgreSQL 18 cluster.
set -euo pipefail
module_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
repo_root="$(cd -- "$module_dir/../.." && pwd)"
pg_bin="${PG_BIN:-/usr/lib/postgresql/18/bin}"
test_port="${TEST_PG_PORT:-55439}"
test_root="$(mktemp -d /tmp/fashion-controller-pg.XXXXXX)"
cleanup() {
    "$pg_bin/pg_ctl" -D "$test_root/data" -m immediate stop >/dev/null 2>&1 || true
    case "$test_root" in /tmp/fashion-controller-pg.*) rm -rf -- "$test_root" ;; esac
}
trap cleanup EXIT
"$pg_bin/initdb" -D "$test_root/data" -U catalog_test -A trust --no-locale -E UTF8 >"$test_root/init.log"
"$pg_bin/pg_ctl" -D "$test_root/data" -l "$test_root/server.log" \
    -o "-h 127.0.0.1 -p $test_port -k $test_root" -w start
"$pg_bin/createdb" -h 127.0.0.1 -p "$test_port" -U catalog_test fashion_store_controller_test
psql -X -h 127.0.0.1 -p "$test_port" -U catalog_test -d fashion_store_controller_test \
    -v ON_ERROR_STOP=1 -f "$repo_root/database/migrations/V001__create_fashion_store.sql" >/dev/null
psql -X -h 127.0.0.1 -p "$test_port" -U catalog_test -d fashion_store_controller_test \
    -v ON_ERROR_STOP=1 -f "$repo_root/database/migrations/V002__complete_history_constraints.sql" >/dev/null
psql -X -h 127.0.0.1 -p "$test_port" -U catalog_test -d fashion_store_controller_test \
    -v ON_ERROR_STOP=1 -f "$repo_root/database/migrations/V003__retain_history_for_removed_products.sql" >/dev/null
export TEST_DB_URL="jdbc:postgresql://127.0.0.1:$test_port/fashion_store_controller_test"
export TEST_DB_USER=catalog_test
export TEST_DB_PASSWORD=''
"$repo_root/main/mvnw" -B -ntp -f "$module_dir/pom.xml" verify
