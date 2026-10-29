# Frontend

The web client will be implemented in this directory.

This workspace is owned by the frontend developer. The backend now serves REST/JSON with session cookies and CSRF; a separate frontend framework has not been selected. Keep frontend source and browser tests here when implementation starts.

Coordinate the public API with the backend developers using the [frontend API design](../backend/backend-design/04-frontend-api.md). Its examples are proposed contracts, not implemented endpoints.

Responsibilities:

- Render catalog, product, account, favorite, cart, and order screens.
- Consume only the Java backend's public API.
- Track user-facing impressions and interactions with the corresponding request ID.
- Provide loading, empty, error, and fallback states.

The frontend must not connect directly to PostgreSQL or the recommendation component.

See [implemented backend endpoints](../backend/README.md) for the current demo API. Bootstrap a session, retain cookies, send X-CSRF-TOKEN for mutations, and refresh the token after login/logout. The complete design contract includes features that are not implemented yet.
