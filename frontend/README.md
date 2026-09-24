# Frontend

The web client will be implemented in this directory.

Responsibilities:

- Render catalog, product, account, favorite, cart, and order screens.
- Consume only the Java backend's public API.
- Track user-facing impressions and interactions with the corresponding request ID.
- Provide loading, empty, error, and fallback states.

The frontend must not connect directly to PostgreSQL or the recommendation component.
