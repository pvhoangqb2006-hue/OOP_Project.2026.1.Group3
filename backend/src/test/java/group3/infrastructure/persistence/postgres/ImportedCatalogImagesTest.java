package group3.infrastructure.persistence.postgres;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImportedCatalogImagesTest {
  @Test
  void readsAbsoluteUrlsWithoutAnImageHost() {
    assertEquals(
        List.of("https://example.test/main.jpg?v=1&size=large", "http://example.test/detail.jpg"),
        ImportedCatalog.resolveImages(
            new String[] {
              " https://example.test/main.jpg?v=1&size=large ",
              "images/local.jpg",
              "HTTP://example.test/detail.jpg",
              "https://example.test/main.jpg?v=1&size=large",
              "https://"
            },
            null));
  }

  @Test
  void resolvesRelativePathsAndSkipsUnsupportedOrMalformedReferences() {
    assertEquals(
        List.of("https://media.example.test/catalog/images/first.jpg", "https://other.example.test/second.jpg"),
        ImportedCatalog.resolveImages(
            new String[] {
              "images/first.jpg",
              "file:///images/private.jpg",
              "//other.example.test/ambiguous.jpg",
              "https://user@other.example.test/private.jpg",
              "https://other.example.test/second.jpg",
              " ",
              "https://other.example.test/malformed%.jpg"
            },
            URI.create("https://media.example.test/catalog/")));
  }
}
