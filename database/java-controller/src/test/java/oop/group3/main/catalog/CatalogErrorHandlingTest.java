package oop.group3.main.catalog;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;

class CatalogErrorHandlingTest {
    private void expectUnavailable(RuntimeException failure) throws Exception {
        var service = new CatalogService(null, "") {
            @Override public CatalogDtos.ProductPage list(CatalogQuery query) { throw failure; }
        };
        var mvc = MockMvcBuilders.standaloneSetup(new CatalogController(service))
                .setControllerAdvice(new CatalogExceptionHandler()).build();
        mvc.perform(get("/api/v1/products"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Database connection unavailable"))
                .andExpect(content().string(not(containsString("internal-only"))));
    }

    @Test void handlesJdbcConnectionFailure() throws Exception {
        expectUnavailable(new CannotGetJdbcConnectionException("internal-only connection detail"));
    }

    @Test void handlesTransactionStartupFailure() throws Exception {
        expectUnavailable(new CannotCreateTransactionException("internal-only transaction detail"));
    }
}
