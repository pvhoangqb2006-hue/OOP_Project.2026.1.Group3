# Fashion Store frontend

Spring MVC controllers in `web/java/group3/storefront/` build the storefront pages using Thymeleaf templates in `web/templates/` and the JavaFX-inspired stylesheet in `web/store.css`. Navigation and shopping actions use ordinary HTML links and forms. The browser works with JavaScript disabled.

## Run the local demo

Install JDK 25 and start Docker with Compose. In VS Code, open the repository root as a folder and wait for the Java extensions to import the Maven projects. Open [demo.java](src/main/java/group3/frontend/demo.java) and click **Run** above `main`, or select **Fashion Store Demo (Local PostgreSQL)** in **Run and Debug**.

To launch from the terminal, run this from the repository root:

```sh
java frontend/src/main/java/group3/frontend/demo.java
```

The launcher starts PostgreSQL on loopback port 55432, applies the repository migrations to a new volume, seeds the sample catalog, builds the Java app, and opens [the storefront](http://127.0.0.1:8080). It sets the demo database URL and user and generates a local password in the Git-ignored `.env.fashion-local` file. Keep that file with the database volume between runs. Maven and Docker may need network access on the first run.

If port 8080 is busy, the demo uses a free local port and prints its URL. Use `--port 8082` to choose a specific storefront port, `--no-browser` to run in a terminal, or `FASHION_DB_PORT` to change the PostgreSQL port. Ctrl+C stops the storefront. The database persists between runs.

## Run against an existing database

Configure `DB_URL`, `DB_USER`, and `DB_PASSWORD` as described in the backend guide, then run `python main.py` from the repository root. Python forwards the Java-rendered pages, form submissions, and REST API through the same local port. The catalog uses image URLs from PostgreSQL when catalog import is enabled.
Set `FASHION_CATALOG_IMAGE_BASE_URL` if the database stores paths relative
to an image host.

The [API contract](http://127.0.0.1:8080/openapi.yaml) is available with either launcher. The existing `python main.py --local-demo` command also starts the Java demo.

## JavaFX desktop client

With the store running, launch the desktop client from the repository root:

```sh
bash backend/mvnw -f frontend/pom.xml javafx:run
```

Set `FASHION_API_BASE_URL` to change the backend URL. Run the desktop client tests with `bash backend/mvnw -f frontend/pom.xml test`.
