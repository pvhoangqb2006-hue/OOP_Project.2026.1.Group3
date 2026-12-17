package oop.group3.main.catalog;

import static oop.group3.main.catalog.CatalogDtos.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CatalogRepository {
    private final NamedParameterJdbcTemplate jdbc;

    // Keep the same visibility rule for list, details, source-ID lookup, and images.
    private static final String VISIBLE = """
            p.status = 'ACTIVE'
            AND EXISTS (SELECT 1 FROM public.product_images i WHERE i.product_id=p.id)
            AND EXISTS (SELECT 1 FROM public.product_variants v WHERE v.product_id=p.id AND v.is_active)
            """;
    private static final String HEADER = """
            SELECT p.id,p.article_id,p.product_code,p.name,p.description,
                   t.id AS type_id,t.source_code AS type_code,t.name AS type_name,t.group_name,
                   c.id AS colour_id,c.source_code AS colour_code,c.name AS colour_name
            FROM public.products p
            JOIN public.product_types t ON t.id=p.product_type_id
            JOIN public.colours c ON c.id=p.colour_id
            """;

    public CatalogRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    private record Filter(String productSql, String variantSql, MapSqlParameterSource parameters) {}

    private Filter filter(CatalogQuery query) {
        StringBuilder product = new StringBuilder("p.status='ACTIVE'");
        StringBuilder variant = new StringBuilder("v.product_id=p.id AND v.is_active AND v.currency_code=:currency");
        var params = new MapSqlParameterSource("currency", query.currency());
        if (!query.q().isEmpty()) {
            product.append(" AND p.name ILIKE :search ESCAPE '!'");
            params.addValue("search", "%" + query.q().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        if (query.productTypeId() != null) {
            product.append(" AND p.product_type_id=:typeId");
            params.addValue("typeId", query.productTypeId());
        }
        if (query.colourId() != null) {
            product.append(" AND p.colour_id=:colourId");
            params.addValue("colourId", query.colourId());
        }
        if (query.minPrice() != null) {
            variant.append(" AND v.selling_price>=:minPrice");
            params.addValue("minPrice", query.minPrice());
        }
        if (query.maxPrice() != null) {
            variant.append(" AND v.selling_price<=:maxPrice");
            params.addValue("maxPrice", query.maxPrice());
        }
        if (query.inStock()) variant.append(" AND v.stock_quantity>0");
        return new Filter(product.toString(), variant.toString(), params);
    }

    public long count(CatalogQuery query) {
        var f = filter(query);
        return jdbc.queryForObject("""
                SELECT count(*) FROM public.products p WHERE %s
                AND EXISTS(SELECT 1 FROM public.product_images i WHERE i.product_id=p.id)
                AND EXISTS(SELECT 1 FROM public.product_variants v WHERE %s)
                """.formatted(f.productSql(), f.variantSql()), f.parameters(), Long.class);
    }

    public List<ProductSummary> list(CatalogQuery query) {
        var f = filter(query);
        f.parameters().addValue("limit", query.size()).addValue("offset", query.offset());
        // Only enum-owned SQL fragments enter ORDER BY. All user values are bound.
        String sql = """
                SELECT p.id,p.article_id,p.product_code,p.name,
                       t.id AS type_id,t.source_code AS type_code,t.name AS type_name,t.group_name,
                       c.id AS colour_id,c.source_code AS colour_code,c.name AS colour_name,
                       a.min_price,a.max_price,a.total_stock,img.id AS image_id
                FROM public.products p
                JOIN public.product_types t ON t.id=p.product_type_id
                JOIN public.colours c ON c.id=p.colour_id
                JOIN LATERAL (
                    SELECT min(v.selling_price) AS min_price,max(v.selling_price) AS max_price,
                           sum(v.stock_quantity) AS total_stock
                    FROM public.product_variants v WHERE %s
                ) a ON a.min_price IS NOT NULL
                JOIN LATERAL (
                    SELECT id FROM public.product_images WHERE product_id=p.id ORDER BY display_order,id LIMIT 1
                ) img ON true
                WHERE %s ORDER BY %s LIMIT :limit OFFSET :offset
                """.formatted(f.variantSql(), f.productSql(), query.sort().sql());
        return jdbc.query(sql, f.parameters(), (r, n) -> new ProductSummary(
                r.getLong("id"), r.getString("article_id"), r.getString("product_code"), r.getString("name"),
                type(r), colour(r), r.getBigDecimal("min_price"), r.getBigDecimal("max_price"), query.currency(),
                r.getLong("total_stock") > 0, r.getLong("total_stock"), imageUrl(r.getLong("id"), r.getLong("image_id"))));
    }

    private record Header(long id, String articleId, String productCode, String name,
            String description, Lookup type, Lookup colour) {}

    private Optional<Header> header(String condition, Object value) {
        return jdbc.query(HEADER + " WHERE " + VISIBLE + " AND " + condition,
                Map.of("key", value), (r, n) -> new Header(r.getLong("id"), r.getString("article_id"),
                r.getString("product_code"), r.getString("name"), r.getString("description"), type(r), colour(r)))
                .stream().findFirst();
    }

    public Optional<ProductDetail> findById(long id) { return header("p.id=:key", id).map(this::detail); }
    public Optional<ProductDetail> findByArticleId(String id) { return header("p.article_id=:key", id).map(this::detail); }

    private ProductDetail detail(Header h) {
        return new ProductDetail(h.id(), h.articleId(), h.productCode(), h.name(), h.description(),
                h.type(), h.colour(), variants(h.id()), images(h.id()));
    }

    public List<Variant> variants(long productId) {
        return jdbc.query("""
                SELECT v.id,v.sku,v.size_id,s.code,s.label,v.selling_price,v.currency_code,v.stock_quantity
                FROM public.product_variants v JOIN public.sizes s ON s.id=v.size_id
                WHERE v.product_id=:id AND v.is_active ORDER BY s.id,v.id
                """, Map.of("id", productId), (r, n) -> new Variant(r.getLong("id"), r.getString("sku"),
                r.getLong("size_id"), r.getString("code"), r.getString("label"), r.getBigDecimal("selling_price"),
                r.getString("currency_code"), r.getInt("stock_quantity"), r.getInt("stock_quantity") > 0));
    }

    private List<Image> images(long id) {
        return jdbc.query("SELECT id,display_order FROM public.product_images WHERE product_id=:id ORDER BY display_order,id",
                Map.of("id", id), (r, n) -> new Image(r.getLong("id"), r.getInt("display_order"), imageUrl(id, r.getLong("id"))));
    }

    public Optional<String> imagePath(long productId, long imageId) {
        return jdbc.query("SELECT i.image_path FROM public.product_images i JOIN public.products p ON p.id=i.product_id WHERE "
                + VISIBLE + " AND p.id=:product AND i.id=:image", Map.of("product", productId, "image", imageId),
                (r, n) -> r.getString("image_path")).stream().findFirst();
    }

    public List<Lookup> productTypes() {
        return jdbc.query("SELECT id,source_code,name,group_name FROM public.product_types ORDER BY group_name,name,id",
                Map.of(), (r, n) -> new Lookup(r.getLong("id"), r.getInt("source_code"), r.getString("name"), r.getString("group_name")));
    }

    public List<Lookup> colours() {
        return jdbc.query("SELECT id,source_code,name FROM public.colours ORDER BY name,id", Map.of(),
                (r, n) -> new Lookup(r.getLong("id"), r.getInt("source_code"), r.getString("name"), null));
    }

    private static Lookup type(ResultSet r) throws SQLException {
        return new Lookup(r.getLong("type_id"), r.getInt("type_code"), r.getString("type_name"), r.getString("group_name"));
    }
    private static Lookup colour(ResultSet r) throws SQLException {
        return new Lookup(r.getLong("colour_id"), r.getInt("colour_code"), r.getString("colour_name"), null);
    }
}
