package group3.infrastructure.persistence.postgres;

import group3.application.port.persistence.CatalogMetadata;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("postgres")
public final class PostgresCatalogMetadata implements CatalogMetadata {
  private final PostgresUnitOfWork tx;

  public PostgresCatalogMetadata(PostgresUnitOfWork tx) {
    this.tx = tx;
  }

  @Override
  public Map<String, Classification> load(List<String> articleIds) {
    if (articleIds.isEmpty()) return Map.of();
    var connection = tx.connection(false);
    try {
      // The local Docker seed has product_types but no H&M staging table.
      boolean hasStaging;
      try (var check = connection.createStatement();
          var row = check.executeQuery("SELECT to_regclass('public.staging_articles') IS NOT NULL")) {
        row.next();
        hasStaging = row.getBoolean(1);
      }
      String sql = """
          SELECT p.article_id, p.product_code, t.group_name, %s
          FROM public.products p
          JOIN public.product_types t ON t.id = p.product_type_id
          %s
          WHERE p.article_id = ANY (?) AND p.status = 'ACTIVE'
            AND EXISTS (SELECT 1 FROM public.product_variants v WHERE v.product_id = p.id
                        AND v.is_active AND v.currency_code = 'VND' AND v.selling_price > 0)
          """.formatted(
              hasStaging ? "a.index_group_name, a.index_name, a.graphical_appearance_name"
                  : "NULL AS index_group_name, NULL AS index_name, NULL AS graphical_appearance_name",
              hasStaging ? "LEFT JOIN public.staging_articles a ON a.article_id = p.article_id" : "");
      var result = new HashMap<String, Classification>();
      var ids = connection.createArrayOf("varchar", articleIds.toArray());
      try (var statement = connection.prepareStatement(sql)) {
        statement.setArray(1, ids);
        try (var rows = statement.executeQuery()) {
          while (rows.next()) {
            result.put(rows.getString("article_id"), new Classification(
                rows.getString("product_code"), rows.getString("index_group_name"),
                rows.getString("index_name"), rows.getString("group_name"),
                rows.getString("graphical_appearance_name")));
          }
        }
      } finally {
        ids.free();
      }
      return result;
    } catch (SQLException failure) {
      throw new IllegalStateException("Cannot read H&M catalog classification. Check SELECT grants.", failure);
    }
  }
}
