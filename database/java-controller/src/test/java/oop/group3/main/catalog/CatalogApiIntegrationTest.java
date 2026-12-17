package oop.group3.main.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Base64;
import java.util.Comparator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1"})
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogApiIntegrationTest {
    private static final Path TEMP = temporaryDirectory();
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j6K0AAAAASUVORK5CYII=");
    @Autowired Environment environment;
    private final HttpClient client = HttpClient.newHttpClient();

    private static Path temporaryDirectory() {
        try { return Files.createTempDirectory("fashion-catalog-media-test-"); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("TEST_DB_URL"));
        properties.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_DB_USER", "catalog_test"));
        properties.add("spring.datasource.password", () -> System.getenv().getOrDefault("TEST_DB_PASSWORD", ""));
        properties.add("fashion.media-root", () -> TEMP.resolve("media").toString());
    }

    @BeforeAll
    void prepare() throws Exception {
        try (Connection c = DriverManager.getConnection(System.getenv("TEST_DB_URL"),
                System.getenv().getOrDefault("TEST_DB_USER", "catalog_test"),
                System.getenv().getOrDefault("TEST_DB_PASSWORD", ""))) {
            try (var result = c.createStatement().executeQuery("SELECT current_database()")) {
                result.next();
                if (!result.getString(1).equals("fashion_store_controller_test"))
                    throw new IllegalStateException("Fixtures require the disposable fashion_store_controller_test database");
            }
            c.createStatement().execute("""
                INSERT INTO product_types(id,source_code,name,group_name) OVERRIDING SYSTEM VALUE VALUES
                    (1,253,'Vest top','Garment Upper body'),(2,94,'Sneakers','Shoes');
                INSERT INTO colours(id,source_code,name) OVERRIDING SYSTEM VALUE VALUES(1,9,'Black'),(2,10,'White');
                INSERT INTO sizes(id,code,label) OVERRIDING SYSTEM VALUE VALUES(1,'APP_M','M'),(2,'APP_L','L'),(3,'SHOE_EU_40','EU 40');
                INSERT INTO products(id,article_id,product_code,name,product_type_id,colour_id,status) OVERRIDING SYSTEM VALUE VALUES
                    (1,'0108775015','0108775','Strap top',1,1,'ACTIVE'),
                    (2,'0108775044','0108775','Sneaker',2,2,'ACTIVE'),
                    (3,'0108775051','0108775','Draft item',1,1,'DRAFT'),
                    (4,'0108775052','0108775','No image',1,1,'ACTIVE'),
                    (5,'0108775053','0108775','No active variant',1,1,'ACTIVE'),
                    (6,'0108775054','0108775','100%_ Cotton!',1,1,'ACTIVE');
                INSERT INTO product_variants(id,product_id,size_id,sku,selling_price,currency_code,stock_quantity,is_active) OVERRIDING SYSTEM VALUE VALUES
                    (1,1,1,'TEST-M',100000,'VND',5,true),(2,1,2,'TEST-L',150000,'VND',0,true),
                    (3,1,3,'TEST-USD',100,'USD',3,true),(4,2,3,'TEST-SHOE',200000,'VND',0,true),
                    (5,3,1,'TEST-DRAFT',50000,'VND',10,true),(6,4,1,'TEST-NOIMG',60000,'VND',2,true),
                    (7,5,1,'TEST-INACTIVE',70000,'VND',2,false),(8,6,1,'TEST-LITERAL',300000,'VND',10,true);
                INSERT INTO product_images(id,product_id,image_path,display_order) OVERRIDING SYSTEM VALUE VALUES
                    (1,1,'images/010/0108775015.png',0),(2,2,'images/missing.png',0),
                    (3,1,'../secret.png',1),(4,1,'images/symlink.png',2),
                    (5,3,'images/draft.png',0),(6,5,'images/inactive.png',0),(7,6,'images/literal.png',0);
                """);
        }
        var media = TEMP.resolve("media");
        Files.createDirectories(media.resolve("images/010"));
        Files.write(media.resolve("images/010/0108775015.png"), PNG);
        Files.write(TEMP.resolve("secret.png"), PNG);
        Files.createSymbolicLink(media.resolve("images/symlink.png"), TEMP.resolve("secret.png"));
    }

    private HttpResponse<byte[]> get(String path) throws Exception {
        int port = environment.getRequiredProperty("local.server.port", Integer.class);
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
    }

    private String json(String path) throws Exception {
        var response = get(path);
        assertThat(response.statusCode()).isEqualTo(200);
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    private int integer(String body, String path) { return JsonPath.read(body, path); }

    @Test void paginatesWithConsistentTotals() throws Exception {
        var first = json("/products?size=1&page=0");
        var second = json("/products?size=1&page=1");
        assertThat(integer(first, "$.totalItems")).isEqualTo(3);
        assertThat(integer(first, "$.totalPages")).isEqualTo(3);
        assertThat(integer(first, "$.items[0].id")).isEqualTo(6);
        assertThat(integer(second, "$.items[0].id")).isEqualTo(2);
    }

    @Test void preservesLeadingZerosAndUsesBigDecimalMoney() throws Exception {
        var detail = json("/products/by-article/0108775015");
        assertThat((String) JsonPath.read(detail, "$.articleId")).isEqualTo("0108775015");
        assertThat(integer(detail, "$.variants.length()")).isEqualTo(3);
        assertThat((Number) JsonPath.read(detail, "$.variants[0].sellingPrice")).hasToString("100000.0");
    }

    @Test void excludesSoldOutProductsWhenRequested() throws Exception {
        assertThat(integer(json("/products?inStock=true"), "$.totalItems")).isEqualTo(2);
    }

    @Test void keepsPriceBoundsOnTheSameVariant() throws Exception {
        assertThat(integer(json("/products?minPrice=120000&maxPrice=130000"), "$.totalItems")).isZero();
    }

    @Test void filtersMatchingStockAndPriceTogether() throws Exception {
        var body = json("/products?minPrice=140000&maxPrice=160000&inStock=true");
        assertThat(integer(body, "$.totalItems")).isZero();
    }

    @Test void filtersCurrency() throws Exception {
        var body = json("/products?currency=usd");
        assertThat(integer(body, "$.totalItems")).isEqualTo(1);
        assertThat((String) JsonPath.read(body, "$.items[0].currencyCode")).isEqualTo("USD");
    }

    @Test void filtersTypeAndColour() throws Exception {
        var body = json("/products?productTypeId=2&colourId=2");
        assertThat(integer(body, "$.totalItems")).isEqualTo(1);
        assertThat(integer(body, "$.items[0].id")).isEqualTo(2);
    }

    @Test void escapesSqlWildcardsInSearch() throws Exception {
        var body = json("/products?q=%25_");
        assertThat(integer(body, "$.totalItems")).isEqualTo(1);
        assertThat(integer(body, "$.items[0].id")).isEqualTo(6);
    }

    @Test void bindsSqlInjectionTextAsAValue() throws Exception {
        assertThat(integer(json("/products?q=%27%20OR%201%3D1%20--"), "$.totalItems")).isZero();
    }

    @Test void sortsByPrice() throws Exception {
        assertThat(integer(json("/products?sort=PRICE_ASC"), "$.items[0].id")).isEqualTo(1);
        assertThat(integer(json("/products?sort=PRICE_DESC"), "$.items[0].id")).isEqualTo(6);
    }

    @Test void handlesAnEmptyPageAndUnknownFilter() throws Exception {
        assertThat(integer(json("/products?page=10000"), "$.items.length()")).isZero();
        assertThat(integer(json("/products?productTypeId=999"), "$.totalItems")).isZero();
    }

    @Test void returnsLookupsAndSoldOutVariants() throws Exception {
        assertThat(integer(json("/product-types"), "$.length()")).isEqualTo(2);
        assertThat(integer(json("/colours"), "$.length()")).isEqualTo(2);
        var variants = json("/products/1/variants");
        assertThat((Boolean) JsonPath.read(variants, "$[1].available")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/products/999", "/products/3", "/products/4", "/products/5", "/products/3/variants",
            "/products/by-article/9999999999", "/products/1/images/2", "/products/2/images/2",
            "/products/1/images/3", "/products/1/images/4", "/products/3/images/5"})
    void hidesUnavailableProductsAndUnsafeImages(String path) throws Exception {
        assertThat(get(path).statusCode()).isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/products?page=-1", "/products?page=10001", "/products?size=0", "/products?size=101",
            "/products?minPrice=-1", "/products?minPrice=2&maxPrice=1", "/products?currency=VN",
            "/products?sort=DROP", "/products?productTypeId=-1", "/products?colourId=0", "/products?size=bad",
            "/products?minPrice=bad", "/products?inStock=bad", "/products/-1", "/products/abc",
            "/products/by-article/108775015"})
    void returnsBadRequestForInvalidInput(String path) throws Exception {
        var response = get(path);
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(new String(response.body(), StandardCharsets.UTF_8)).doesNotContain("password", "SELECT ");
    }

    @Test void servesImageBytesWithCaching() throws Exception {
        var response = get("/products/1/images/1");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(PNG);
        assertThat(response.headers().firstValue("Content-Type")).contains("image/png");
        assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("max-age=86400");
    }

    @AfterAll void cleanup() throws Exception {
        client.close();
        try (var files = Files.walk(TEMP)) {
            for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
        }
    }
}
