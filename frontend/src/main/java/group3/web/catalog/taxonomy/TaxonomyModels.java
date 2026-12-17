package group3.web.catalog.taxonomy;

import java.util.List;
import org.springframework.web.util.UriComponentsBuilder;

public final class TaxonomyModels {
  private TaxonomyModels() {}

  public record FilterQuery(
      String q, String category, String brand, String size, String color, String sort) {
    public String toShopHref(String deptCode) {
      UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/shop");
      appendIfPresent(builder, "dept", deptCode);
      appendIfPresent(builder, "q", q);
      appendIfPresent(builder, "category", category);
      appendIfPresent(builder, "brand", brand);
      appendIfPresent(builder, "size", size);
      appendIfPresent(builder, "color", color);
      appendIfPresent(builder, "sort", sort);
      return builder.build().encode().toUriString();
    }

    private static void appendIfPresent(UriComponentsBuilder builder, String name, String value) {
      if (value != null && !value.isBlank()) {
        builder.queryParam(name, value.strip());
      }
    }
  }

  public record MenuEntry(String label, FilterQuery filter, String href) {}

  public record MenuColumn(String heading, List<MenuEntry> entries) {}

  public record EditorialCampaign(
      String eyebrow,
      String title,
      String subtitle,
      String ctaLabel,
      String styleClass,
      boolean darkSurface,
      String href) {}

  public record DepartmentMenuView(
      String code,
      String displayName,
      String kaggleIndexGroup,
      String tagline,
      boolean saleAccent,
      String defaultHref,
      List<MenuColumn> columns,
      EditorialCampaign spotlight,
      List<String> sizePresets) {}
}
