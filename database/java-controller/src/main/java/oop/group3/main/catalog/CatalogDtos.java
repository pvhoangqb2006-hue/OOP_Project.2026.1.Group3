package oop.group3.main.catalog;

import java.math.BigDecimal;
import java.util.List;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record Lookup(long id, int sourceCode, String name, String groupName) {}

    public record ProductSummary(long id, String articleId, String productCode, String name,
            Lookup productType, Lookup colour, BigDecimal minPrice, BigDecimal maxPrice,
            String currencyCode, boolean inStock, long totalStock, String thumbnailUrl) {}

    public record ProductPage(List<ProductSummary> items, int page, int size, long totalItems,
            long totalPages) {}

    public record Variant(long id, String sku, long sizeId, String sizeCode, String sizeLabel,
            BigDecimal sellingPrice, String currencyCode, int stockQuantity, boolean available) {}

    public record Image(long id, int displayOrder, String url) {}

    public record ProductDetail(long id, String articleId, String productCode, String name,
            String description, Lookup productType, Lookup colour, List<Variant> variants,
            List<Image> images) {}

    public static String imageUrl(long productId, long imageId) {
        return "/api/v1/products/" + productId + "/images/" + imageId;
    }
}
