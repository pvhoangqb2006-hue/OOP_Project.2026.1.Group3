# Documentation

Shared project documentation and course-design artifacts belong here. Keep documents directly in this directory until there is enough content to justify a subdirectory.

- [FashionStoreUCDiag.asta](FashionStoreUCDiag.asta) is the editable use-case diagram.
- [UseCase Diagram0.png](UseCase%20Diagram0.png) is the exported diagram.
- [Backend design](../backend/backend-design/README.md) contains backend architecture, database design, API contracts, and acceptance criteria.
- [Database workspace](../database/README.md) describes ownership of executable SQL and seed data.
- [Current backend package map — 29/10/2026](../backend/backend-design/10-package-structure.md) describes the renamed layers, business packages, request/response records and OOP boundaries. The refactored backend passes all 22 tests and packages successfully.
- [Historical backend review — 27/10/2026](backend-review-2026-10-27.md) records that snapshot's source, build results, flow diagrams, feature inventory and OOP implementation. Its missing entry point was addressed during the 29/10 refactor; its old paths remain historical references.
- [Historical backend review — 21/10/2026](fashion-backend-review.md) records the earlier JavaFX prototype review; its paths and findings describe that older snapshot.

The diagram and Astah source were moved from the former root `Design/` directory without changing their contents. Add shared API specifications, reports, and other team documents here as they are produced.

Private recommendation implementation details must remain outside public documentation.
