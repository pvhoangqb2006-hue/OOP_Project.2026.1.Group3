package group3.web.catalog.taxonomy;

import group3.application.catalog.CatalogDirectory;
import group3.application.catalog.CatalogDirectory.Entry;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.web.util.UriUtils;

/** A single directory shared by the header, result filters and article breadcrumbs for this request. */
public final class CatalogNavigation {
  public record Link(String label, String href) {}
  public record Node(String key, String value, Link link, int count, List<Node> children) {}
  public record Options(Map<String, String> types, List<String> styles, List<String> patterns,
      List<String> colors, List<String> sizes) {}

  private record Level(String key, Function<Entry, String> value) {}
  private static final List<Level> LEVELS = List.of(
      new Level("dept", Entry::dept), new Level("index", Entry::index),
      new Level("group", Entry::group), new Level("category", Entry::category),
      new Level("style", Entry::style));

  private final CatalogDirectory directory;
  private final Map<String, Entry> articles;
  private final List<Node> departments;
  // Shared across the recommendation rails on this page only.
  private final Map<String, String> displayedArticles = new HashMap<>();

  public CatalogNavigation(CatalogDirectory directory) {
    this.directory = directory;
    articles = directory.entries().stream().collect(Collectors.toMap(Entry::id, Function.identity()));
    departments = nodes(directory.entries(), Map.of(), 0);
  }

  public CatalogDirectory directory() {
    return directory;
  }

  public List<Node> departments() {
    return departments;
  }

  private static List<Node> nodes(List<Entry> entries, Map<String, String> path, int depth) {
    // Styles can number in the thousands. Show them only after choosing a product type.
    if (depth == 4) return List.of();
    Level level = LEVELS.get(depth);
    var groups = entries.stream().collect(Collectors.groupingBy(
        e -> Objects.toString(level.value().apply(e), ""), TreeMap::new, Collectors.toList()));
    var nodes = new ArrayList<Node>();
    groups.forEach((value, items) -> {
      if (value.isEmpty()) {
        nodes.addAll(nodes(items, path, depth + 1));
      } else {
        var next = new LinkedHashMap<>(path);
        next.put(level.key(), value);
        String label = switch (level.key()) {
          case "dept" -> departmentLabel(value);
          case "category" -> items.getFirst().type();
          default -> value;
        };
        int count = Math.toIntExact(items.stream().map(Entry::productKey).distinct().count());
        nodes.add(new Node(level.key(), value, new Link(label, href(next)), count,
            nodes(items, next, depth + 1)));
      }
    });
    Comparator<Node> byLabel = Comparator.comparing(node -> node.link().label());
    if (depth == 0) {
      byLabel = Comparator.comparingInt((Node node) -> departmentOrder(node.link().label()))
          .thenComparing(byLabel);
    }
    nodes.sort(byLabel);
    return List.copyOf(nodes);
  }

  // Only rename groups that exist in the directory. URLs still use the database value.
  private static String departmentLabel(String value) {
    return switch (value) {
      case "Ladieswear" -> "Ladies";
      case "Menswear" -> "Men";
      case "Baby/Children" -> "Kids & Baby";
      default -> value;
    };
  }

  private static int departmentOrder(String label) {
    return switch (label) {
      case "Ladies" -> 0;
      case "Men" -> 1;
      case "Divided" -> 2;
      case "Kids & Baby" -> 3;
      case "Sport" -> 4;
      case "Sale" -> 5;
      default -> 6;
    };
  }

  public List<Link> articlePath(String id) {
    var article = articles.get(id);
    if (article == null) return List.of();
    var path = new LinkedHashMap<String, String>();
    LEVELS.forEach(level -> path.put(level.key(), level.value().apply(article)));
    return breadcrumbs(path);
  }

  public List<Link> breadcrumbs(Map<String, String> filters) {
    var path = new LinkedHashMap<String, String>();
    var links = new ArrayList<Link>();
    for (Level level : LEVELS) {
      String value = filters.get(level.key());
      if (value == null || value.isBlank()) continue;
      path.put(level.key(), value);
      String label = switch (level.key()) {
        case "dept" -> departmentLabel(value);
        case "category" -> directory.entries().stream().filter(e -> e.category().equals(value))
            .map(Entry::type).findFirst().orElse("Unknown type");
        default -> value;
      };
      links.add(new Link(label, href(path)));
    }
    return links;
  }

  public List<Node> children(List<Link> path) {
    List<Node> current = departments;
    for (Link link : path) {
      var node = current.stream().filter(n -> n.link().equals(link)).findFirst();
      if (node.isEmpty()) return List.of();
      current = node.get().children();
    }
    return current;
  }

  public void registerDisplayed(String articleId) {
    Entry entry = articles.get(articleId);
    if (entry != null) displayedArticles.put(entry.productKey(), articleId);
  }

  /** Keep the original recommendation IDs so click and impression events refer to the right article. */
  public <T> List<T> distinctRecommendations(List<T> ranked, Function<T, String> articleId,
      String anchorId, int limit) {
    var seen = new HashSet<String>();
    Entry anchor = articles.get(anchorId);
    if (anchor != null) seen.add(anchor.productKey());
    var result = new ArrayList<T>();
    for (T item : ranked) {
      Entry entry = articles.get(articleId.apply(item));
      if (entry == null || seen.contains(entry.productKey())) continue;
      String chosen = displayedArticles.computeIfAbsent(entry.productKey(), key -> entry.id());
      if (!chosen.equals(entry.id())) continue;
      seen.add(entry.productKey());
      result.add(item);
      if (result.size() == limit) break;
    }
    return List.copyOf(result);
  }

  public String appearance(String articleId) {
    Entry e = articles.get(articleId);
    if (e == null) return "";
    String colors = String.join(", ", e.colors());
    return e.pattern() == null ? colors : e.pattern() + " · " + colors;
  }

  public Options options(Map<String, String> filters) {
    var parent = new CatalogDirectory.Branch(filters.get("dept"), filters.get("index"),
        filters.get("group"), null, null);
    var types = new LinkedHashMap<String, String>();
    var branch = directory.entries().stream().filter(parent::matches)
        .sorted(java.util.Comparator.comparing(Entry::type)).toList();
    branch.forEach(e -> types.put(e.category(), e.type()));
    String category = filters.get("category");
    var byType = branch.stream().filter(e -> category == null || category.equals(e.category())).toList();
    var styles = category == null ? List.<String>of()
        : byType.stream().map(Entry::style).distinct().sorted().toList();
    var byStyle = byType.stream().filter(e -> !filters.containsKey("style")
        || e.style().equals(filters.get("style"))).toList();
    var patterns = byStyle.stream().map(Entry::pattern).filter(Objects::nonNull).distinct().sorted().toList();
    var selected = byStyle.stream().filter(e -> !filters.containsKey("pattern")
        || filters.get("pattern").equals(e.pattern())).toList();
    return new Options(types, styles, patterns,
        selected.stream().flatMap(e -> e.colors().stream()).distinct().sorted().toList(),
        selected.stream().flatMap(e -> e.sizes().stream()).distinct().sorted().toList());
  }

  public static String href(Map<String, String> filters) {
    if (filters.isEmpty()) return "/shop";
    return filters.entrySet().stream()
        .map(e -> UriUtils.encode(e.getKey(), StandardCharsets.UTF_8) + "="
            + UriUtils.encode(e.getValue(), StandardCharsets.UTF_8))
        .collect(Collectors.joining("&", "/shop?", ""));
  }
}
