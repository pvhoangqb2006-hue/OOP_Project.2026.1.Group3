# Database query verification

Run the 500-check suite against the populated mock database:

```bash
python3 database/tests/run_500_queries.py --database fashion_store
```

Requires Python 3 and psql; no third-party Python driver is required. The database
role needs permission to create temporary objects and exercise the store tables.
Use `--generate-only` to review the SQL without connecting to PostgreSQL.

The suite runs 50 schema/data checks, 100 catalog queries, 100 inventory queries,
100 history queries, 30 reporting queries, 60 fixture workflows, and 60 expected
constraint rejections. It targets the profiled initial mock dataset and expects
its counts and price/stock bounds. It is a sequential verification suite, not a
concurrency benchmark or a Java checkout/authentication test.

All writes occur inside one transaction that is rolled back. Explicit negative
fixture IDs avoid advancing identity sequences. Before/after snapshots verify
catalog and inventory fingerprints, historical row counts, live-store counts,
and sequence values. Expected rejections pass only when PostgreSQL returns the
specific expected SQLSTATE. Assertion failures and unexpected SQL errors fail.

Results are written to `database/test-results/` by default:

- `queries-500.sql`: setup, the 500 labeled test statements, export, and rollback.
- `queries-500-results.csv`: each check's outcome, SQLSTATE, timing, and message.
- `queries-500-summary.json`: totals, category counts, failures, and slow queries.

Setup, fixture creation, logging, snapshots, and transaction-control statements
are additional to the 500 test statements. PostgreSQL execution timings are
measured inside each test; they exclude most client/network overhead.
