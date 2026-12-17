package oop.group3.main.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CatalogQueryTest {
    @Test void boundsPaginationBeforeComputingOffset() {
        var query = new CatalogQuery(10000, 100, null, null, null, null, null, null, false, null);
        assertThat(query.offset()).isEqualTo(1_000_000L);
        assertThat(query.currency()).isEqualTo("VND");
        assertThat(query.sort()).isEqualTo(CatalogQuery.Sort.NEWEST);
    }

    @Test void rejectsAnOversizedSearch() {
        assertThatIllegalArgumentException().isThrownBy(() -> new CatalogQuery(0, 20, "x".repeat(101),
                null, null, null, null, "VND", false, null));
    }

    @Test void doesNotConvertMoneyThroughDouble() {
        var value = new BigDecimal("1234567890.12");
        var query = new CatalogQuery(0, 20, " test ", null, null, value, value, "vnd", false, null);
        assertThat(query.minPrice()).isEqualByComparingTo("1234567890.12");
        assertThat(query.q()).isEqualTo("test");
    }
}
