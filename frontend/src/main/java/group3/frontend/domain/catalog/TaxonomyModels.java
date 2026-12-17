package group3.frontend.domain.catalog;

import group3.frontend.api.dto.CatalogDtos.CatalogFilter;
import java.util.List;

public final class TaxonomyModels {
  private TaxonomyModels() {}

  public record MenuEntry(String label, CatalogFilter filter) {}

  public record MenuColumn(String heading, List<MenuEntry> entries) {}

  public record EditorialCampaign(
      String eyebrow,
      String title,
      String subtitle,
      String ctaLabel,
      String styleClass,
      boolean darkSurface) {}
}
