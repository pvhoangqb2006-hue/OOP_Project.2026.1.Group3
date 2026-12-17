package oop.group3.main.catalog;

import java.math.BigDecimal;
import java.util.Locale;

public record CatalogQuery(int page, int size, String q, Long productTypeId, Long colourId,
        BigDecimal minPrice, BigDecimal maxPrice, String currency, boolean inStock, Sort sort) {

    public enum Sort {
        NEWEST("p.id DESC"), NAME_ASC("p.name ASC, p.id ASC"),
        PRICE_ASC("a.min_price ASC, p.id ASC"), PRICE_DESC("a.min_price DESC, p.id ASC");

        private final String sql;
        Sort(String sql) { this.sql = sql; }
        public String sql() { return sql; }
    }

    public CatalogQuery {
        if (page < 0 || page > 10_000) throw new IllegalArgumentException("page must be between 0 and 10000");
        if (size < 1 || size > 100) throw new IllegalArgumentException("size must be between 1 and 100");
        q = q == null ? "" : q.strip();
        if (q.length() > 100) throw new IllegalArgumentException("q must contain at most 100 characters");
        if (productTypeId != null && productTypeId <= 0) throw new IllegalArgumentException("productTypeId must be positive");
        if (colourId != null && colourId <= 0) throw new IllegalArgumentException("colourId must be positive");
        if (minPrice != null && minPrice.signum() < 0) throw new IllegalArgumentException("minPrice must not be negative");
        if (maxPrice != null && maxPrice.signum() < 0) throw new IllegalArgumentException("maxPrice must not be negative");
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0)
            throw new IllegalArgumentException("minPrice must not exceed maxPrice");
        currency = currency == null ? "VND" : currency.strip().toUpperCase(Locale.ROOT);
        if (!currency.matches("[A-Z]{3}")) throw new IllegalArgumentException("currency must be a three-letter code");
        if (sort == null) sort = Sort.NEWEST;
    }

    public static Sort parseSort(String value) {
        try {
            return Sort.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("sort must be NEWEST, NAME_ASC, PRICE_ASC, or PRICE_DESC");
        }
    }

    public long offset() { return (long) page * size; }
}
