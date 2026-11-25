package oop.group3.main.catalog;

import static oop.group3.main.catalog.CatalogDtos.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {
    private final CatalogService service;

    public CatalogController(CatalogService service) { this.service = service; }

    @GetMapping("/products")
    public ProductPage products(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long productTypeId,
            @RequestParam(required = false) Long colourId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "VND") String currency,
            @RequestParam(defaultValue = "false") boolean inStock,
            @RequestParam(defaultValue = "NEWEST") String sort) {
        return service.list(new CatalogQuery(page, size, q, productTypeId, colourId,
                minPrice, maxPrice, currency, inStock, CatalogQuery.parseSort(sort)));
    }

    @GetMapping("/products/{id}")
    public ProductDetail product(@PathVariable long id) { return service.find(id); }

    @GetMapping("/products/by-article/{articleId}")
    public ProductDetail article(@PathVariable String articleId) { return service.findArticle(articleId); }

    @GetMapping("/products/{id}/variants")
    public List<Variant> variants(@PathVariable long id) { return service.variants(id); }

    @GetMapping("/product-types")
    public List<Lookup> productTypes() { return service.productTypes(); }

    @GetMapping("/colours")
    public List<Lookup> colours() { return service.colours(); }

    @GetMapping("/products/{productId}/images/{imageId}")
    public ResponseEntity<Resource> image(@PathVariable long productId, @PathVariable long imageId) {
        var file = service.image(productId, imageId);
        var type = file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")
                ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.maxAge(Duration.ofDays(1)))
                .body(new FileSystemResource(file));
    }
}
