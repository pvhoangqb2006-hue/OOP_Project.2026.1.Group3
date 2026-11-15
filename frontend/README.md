# JavaFX Frontend

## Requirements
- JDK 25
- Internet access on first run so Maven can download dependencies

## Run
From the repository root, start the backend in one terminal. Demo seeding adds a sample product:
```bash
FASHION_DEMO_SEED=true \
FASHION_DEMO_ADMIN_EMAIL=manager@example.test \
FASHION_DEMO_ADMIN_PASSWORD='local-demo-password' \
bash backend/mvnw -f backend/pom.xml spring-boot:run
```

In another terminal, launch the frontend:
```bash
bash backend/mvnw -f frontend/pom.xml javafx:run
```

The app connects to `http://localhost:8080` by default. To use another backend URL,set `FASHION_API_BASE_URL` before launching.

Browse and search products, use **Load more** for additional results, and select a product to see its details and variants. The app also shows the backend's home recommendations. It starts as an anonymous guest; login and shopping actions are not part of this frontend slice.

## Test
```bash
bash backend/mvnw -f frontend/pom.xml test
```
