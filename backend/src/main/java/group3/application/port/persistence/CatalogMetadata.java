package group3.application.port.persistence;

import java.util.List;
import java.util.Map;

/** Classification of imported articles, keyed by the original article_id, never by product name. */
public interface CatalogMetadata {
  record Classification(String productCode, String department, String index, String group, String pattern) {}

  Map<String, Classification> load(List<String> articleIds);
}
