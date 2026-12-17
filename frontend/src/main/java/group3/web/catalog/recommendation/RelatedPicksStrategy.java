package group3.web.catalog.recommendation;

import group3.application.catalog.CatalogService;
import group3.application.recommendation.RecommendationService;
import group3.domain.recommendation.RecommendationPlacement;
import group3.presentation.contract.catalog.ArticleDetailResponse;
import group3.presentation.contract.catalog.ArticleSummaryResponse;
import group3.presentation.contract.catalog.SkuResponse;
import group3.presentation.contract.recommendation.RecommendationResponse;
import group3.web.catalog.recommendation.RecommendationRail.RecommendationCard;
import group3.web.tracking.StorefrontTracking;
import java.util.ArrayList;
import java.util.List;

public final class RelatedPicksStrategy implements RecommendationStrategy {
  @Override
  public String railId() {
    return "related";
  }

  @Override
  public String title(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Most popular with this item";
  }

  @Override
  public String subtitle(ArticleDetailResponse anchor, SkuResponse selectedSku) {
    return "Frequently picked together by shoppers";
  }

  @Override
  public RecommendationRail evaluate(
      ArticleDetailResponse anchor,
      SkuResponse selectedSku,
      CatalogService catalog,
      RecommendationService recommendations,
      StorefrontTracking tracking,
      int limit) {
    if (anchor == null || recommendations == null || limit < 1) {
      return RecommendationRail.empty(railId(), title(anchor, selectedSku), subtitle(anchor, selectedSku));
    }
    RecommendationResponse response =
        tracking != null
            ? tracking.strip(
                () ->
                    RecommendationResponse.of(
                        recommendations.recommend(
                            RecommendationPlacement.RELATED, anchor.articleId(), limit)))
            : safeRecommend(recommendations, anchor.articleId(), limit);
    if (response == null || response.items() == null || response.items().isEmpty()) {
      return RecommendationRail.empty(railId(), title(anchor, selectedSku), subtitle(anchor, selectedSku));
    }
    List<RecommendationCard> cards = new ArrayList<>();
    for (RecommendationResponse.Item item : response.items()) {
      if (item == null || item.article() == null) {
        continue;
      }
      ArticleSummaryResponse article = item.article();
      if (anchor.articleId().equals(article.articleId())) {
        continue;
      }
      String reason =
          item.reasonCode() != null && !item.reasonCode().isBlank() ? item.reasonCode() : null;
      cards.add(new RecommendationCard(article, reason));
      if (cards.size() >= limit) {
        break;
      }
    }
    return new RecommendationRail(
        railId(),
        title(anchor, selectedSku),
        subtitle(anchor, selectedSku),
        response.requestId(),
        cards);
  }

  private static RecommendationResponse safeRecommend(
      RecommendationService recommendations, String articleId, int limit) {
    try {
      return RecommendationResponse.of(
          recommendations.recommend(RecommendationPlacement.RELATED, articleId, limit));
    } catch (RuntimeException unavailable) {
      return null;
    }
  }
}
