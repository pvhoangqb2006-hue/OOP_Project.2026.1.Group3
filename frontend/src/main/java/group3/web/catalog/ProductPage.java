package group3.web.catalog;

import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import group3.web.catalog.recommendation.RecommendationRail;
import group3.web.view.PageView;
import group3.web.view.StorePage;
import java.util.LinkedHashSet;
import java.util.List;

public record ProductPage(
    ArticleDetailResponse item,
    SkuResponse selected,
    Gallery gallery,
    String recommendationId,
    AddToCartView addToCart,
    RecommendationResponse related,
    List<ArticleSummaryResponse> similar,
    String departmentName,
    String departmentHref,
    List<RecommendationRail> recommendationRails)
    implements StorePage {
  private static final PageView VIEW = new PageView("pages/product", "product");

  public ProductPage {
    similar = similar == null ? List.of() : List.copyOf(similar);
    recommendationRails =
        recommendationRails == null ? List.of() : List.copyOf(recommendationRails);
  }

  @Override
  public PageView view() {
    return VIEW;
  }

  public record Gallery(List<String> images, int photo) {
    public Gallery {
      images = List.copyOf(new LinkedHashSet<>(images));
      photo = Math.clamp(photo, 0, Math.max(0, images.size() - 1));
    }

    public String currentImage() {
      return images.isEmpty() ? null : images.get(photo);
    }
  }

  public record AddToCartView(String sku, int existing, int remaining, long revision, String key) {}
}
