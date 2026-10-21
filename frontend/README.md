# Frontend

The web client will be implemented in this directory.

This workspace is owned by the frontend developer. The existing Vaadin bootstrap in `backend/src/main/frontend/` is part of the starter backend; a separate frontend framework has not been selected. Keep frontend source and browser tests here when implementation starts.

Coordinate the public API with the backend developers using the [frontend API design](../backend/backend-design/04-frontend-api.md). Its examples are proposed contracts, not implemented endpoints.

Responsibilities:

- Render catalog, product, account, favorite, cart, and order screens.
- Consume only the Java backend's public API.
- Track user-facing impressions and interactions with the corresponding request ID.
- Provide loading, empty, error, and fallback states.

The frontend must not connect directly to PostgreSQL or the recommendation component.
