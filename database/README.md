# Database

This directory is owned by the database developer and contains executable SQL and database assets. No schema or seed scripts have been implemented yet.

Create `migrations/` with the first versioned schema change and `seed/` with the first small, deterministic local/test dataset. Keep migrations ordered and immutable after release; seed/import scripts must be safely repeatable.

Coordinate table names, identifiers, constraints, and persistence mapping with the two backend developers. The proposed schema is documented in [backend/backend-design/03-database.md](../backend/backend-design/03-database.md).

The migration runner is not configured yet. When one is introduced, choose and document one execution path so the same migration is not maintained in both this directory and the backend resources.

Production credentials, database dumps, and private customer data must never be committed here.
