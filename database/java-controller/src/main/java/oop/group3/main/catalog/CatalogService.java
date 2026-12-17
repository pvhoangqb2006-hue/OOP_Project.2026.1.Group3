package oop.group3.main.catalog;

import static oop.group3.main.catalog.CatalogDtos.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, timeout = 15)
public class CatalogService {
    private final CatalogRepository repository;
    private final Path mediaRoot;

    public CatalogService(CatalogRepository repository, @Value("${fashion.media-root:}") String mediaRoot) {
        this.repository = repository;
        this.mediaRoot = mediaRoot.isBlank() ? null : Path.of(mediaRoot).toAbsolutePath().normalize();
    }

    public ProductPage list(CatalogQuery query) {
        long total = repository.count(query);
        var items = total == 0 ? List.<ProductSummary>of() : repository.list(query);
        long pages = total / query.size() + (total % query.size() == 0 ? 0 : 1);
        return new ProductPage(items, query.page(), query.size(), total, pages);
    }

    public ProductDetail find(long id) {
        positive(id);
        return repository.findById(id).orElseThrow(CatalogService::notFound);
    }

    public ProductDetail findArticle(String articleId) {
        if (!articleId.matches("[0-9]{10}")) throw new IllegalArgumentException("articleId must contain exactly ten digits");
        return repository.findByArticleId(articleId).orElseThrow(CatalogService::notFound);
    }

    public List<Variant> variants(long id) { return find(id).variants(); }
    public List<Lookup> productTypes() { return repository.productTypes(); }
    public List<Lookup> colours() { return repository.colours(); }

    public Path image(long productId, long imageId) {
        positive(productId);
        positive(imageId);
        String relative = repository.imagePath(productId, imageId).orElseThrow(CatalogService::notFound);
        if (mediaRoot == null || !Files.isDirectory(mediaRoot)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is not configured or available");
        }
        try {
            Path root = mediaRoot.toRealPath();
            Path stored = Path.of(relative);
            if (stored.isAbsolute()) throw notFound();
            Path candidate = root.resolve(stored).normalize();
            if (!candidate.startsWith(root)) throw notFound();
            Path real = candidate.toRealPath();
            String name = real.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!real.startsWith(root) || !Files.isRegularFile(real)
                    || !(name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png"))) throw notFound();
            return real;
        } catch (IOException e) {
            throw notFound();
        }
    }

    private static void positive(long id) {
        if (id <= 0) throw new IllegalArgumentException("Identifiers must be positive");
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Product or image not found");
    }
}
