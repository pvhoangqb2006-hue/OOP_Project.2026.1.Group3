package group3.presentation.contract.catalog;

public record CatalogPageResponse(
    java.util.List<ArticleSummaryResponse> items, String nextCursor, String catalogRevision) {}
