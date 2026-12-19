package group3.application.catalog;

import group3.application.port.persistence.CatalogMetadata;
import group3.application.port.persistence.CatalogMetadata.Classification;
import group3.domain.catalog.Product;
import group3.domain.catalog.ProductVariant;
import group3.shared.crypto.Fingerprint;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** One entry per visible article, independent of the number of sizes and images. */
public record CatalogDirectory(List<Entry> entries) {
  public CatalogDirectory {
    entries = List.copyOf(entries);
  }

  public record Entry(String id, String productCode, String dept, String index, String group, String category,
      String type, String style, String pattern, List<String> colors, List<String> sizes,
      BigDecimal price, String imageUrl) {
    // Native store products do not have an H&M code and must stay independent.
    public String productKey() {
      return productCode == null || productCode.isBlank() ? "article:" + id : "code:" + productCode;
    }
  }

  public record Branch(String dept, String index, String group, String style, String pattern) {
    public Branch {
      dept = clean(dept);
      index = clean(index);
      group = clean(group);
      style = clean(style);
      pattern = clean(pattern);
    }

    public boolean matches(Entry entry) {
      return (dept == null || dept.equals(entry.dept()))
          && (index == null || index.equals(entry.index()))
          && (group == null || group.equals(entry.group()))
          && (style == null || style.equals(entry.style()))
          && (pattern == null || pattern.equals(entry.pattern()));
    }
  }

  public record Selection(Map<String, String> productKeys, String fingerprint) {
    public Set<String> articleIds() {
      return productKeys.keySet();
    }

    public Set<String> representativeArticleIds() {
      return Set.copyOf(productKeys.entrySet().stream().collect(Collectors.toMap(
          Map.Entry::getValue, Map.Entry::getKey,
          java.util.function.BinaryOperator.minBy(String::compareTo))).values());
    }
  }

  /** Source articles in the same product family, including the current article. */
  public List<Entry> articleFamily(String articleId) {
    var current = entries.stream().filter(entry -> entry.id().equals(articleId)).findFirst();
    if (current.isEmpty() || clean(current.get().productCode()) == null) return List.of();
    String code = current.get().productCode();
    return entries.stream().filter(entry -> code.equals(entry.productCode()))
        .sorted(java.util.Comparator.comparing(Entry::id)).toList();
  }

  public Selection select(Branch branch) {
    var keys = entries.stream().filter(branch::matches)
        .collect(Collectors.toUnmodifiableMap(Entry::id, Entry::productKey));
    // Reassigning a product code can change page boundaries even if article IDs stay the same.
    String membership = Fingerprint.of(keys.keySet().stream().sorted()
        .flatMap(id -> Stream.of(id, keys.get(id))).toArray(String[]::new));
    return new Selection(keys, Fingerprint.of(branch.dept(), branch.index(), branch.group(),
        branch.style(), branch.pattern(), membership));
  }

  static CatalogDirectory from(List<Product> products, CatalogMetadata source) {
    var imported = products.stream().filter(CatalogDirectory::isImported).map(Product::getId).toList();
    var metadata = source.load(imported);
    var entries = new ArrayList<Entry>();
    for (var product : products) {
      Classification data = metadata.get(product.getId());
      if (isImported(product) && data == null) continue;
      String dept = data == null ? null : clean(data.department());
      String group = data == null ? null : clean(data.group());
      var category = product.getCategory();
      var variants = product.getVariants();
      entries.add(new Entry(product.getId(), data == null ? null : clean(data.productCode()),
          dept != null ? dept : group != null ? group : category.getName(),
          data == null ? null : clean(data.index()), dept == null ? null : group,
          category.getId(), category.getName(), product.getName(),
          data == null ? null : clean(data.pattern()),
          variants.stream().map(ProductVariant::getColor).distinct().toList(),
          variants.stream().map(ProductVariant::getSize).distinct().toList(), product.getPrice().amount(),
          product.getMainImage()));
    }
    return new CatalogDirectory(entries);
  }

  private static boolean isImported(Product product) {
    return product.getCategory().getId().startsWith("hm-type-");
  }

  private static String clean(String text) {
    return text == null || text.isBlank() ? null : text.strip();
  }
}
