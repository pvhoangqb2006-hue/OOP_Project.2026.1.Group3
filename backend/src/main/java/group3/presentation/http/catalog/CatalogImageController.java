package group3.presentation.http.catalog;

import group3.presentation.contract.catalog.CatalogImageUrl;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.ConcurrentLruCache;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Serves local H&M photos through the same origin as the storefront. */
@RestController
@ConditionalOnProperty(name = "fashion.catalog.image-directory")
final class CatalogImageController {
  private static final int PREVIEW_WIDTH = 400;
  private record Photo(Path path, long modified) {}
  private final Path directory;
  private final ConcurrentLruCache<Photo, Resource> previews =
      new ConcurrentLruCache<>(512, CatalogImageController::thumbnail);

  CatalogImageController(@Value("${fashion.catalog.image-directory}") String directory)
      throws IOException {
    if (directory.isBlank()) throw new IllegalArgumentException("Missing catalog image directory");
    this.directory = Path.of(directory).toRealPath();
    if (!Files.isDirectory(this.directory)) throw new IOException("Invalid catalog image directory");
  }

  @GetMapping(value = CatalogImageUrl.PATH + "{id}.jpg", produces = MediaType.IMAGE_JPEG_VALUE)
  ResponseEntity<Resource> image(@PathVariable String id,
      @RequestParam(defaultValue = "false") boolean thumbnail) throws IOException {
    if (!id.matches("[0-9]{10}")) return ResponseEntity.notFound().build();
    Path shard = directory.resolve(id.substring(0, 3));
    Path file = shard.resolve(id + ".jpg");
    if (Files.isSymbolicLink(shard) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
      return ResponseEntity.notFound().build();
    }
    long modified = Files.getLastModifiedTime(file).toMillis();
    Resource image = thumbnail ? previews.get(new Photo(file, modified)) : new FileSystemResource(file);
    return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).lastModified(modified)
        .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
        .body(image);
  }

  private static Resource thumbnail(Photo photo) {
    try (var input = new FileImageInputStream(photo.path().toFile())) {
      var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
      try {
        reader.setInput(input, true, true);
        int width = reader.getWidth(0);
        if (width <= PREVIEW_WIDTH) return new FileSystemResource(photo.path());
        int height = Math.max(1, Math.round((float) reader.getHeight(0) * PREVIEW_WIDTH / width));
        // Subsample during JPEG decoding to avoid allocating the full photo for every card.
        var params = reader.getDefaultReadParam();
        int step = width / PREVIEW_WIDTH;
        params.setSourceSubsampling(step, step, 0, 0);
        var source = reader.read(0, params);
        var scaled = new BufferedImage(PREVIEW_WIDTH, height, BufferedImage.TYPE_INT_RGB);
        var graphics = scaled.createGraphics();
        try {
          graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
              RenderingHints.VALUE_INTERPOLATION_BILINEAR);
          graphics.drawImage(source, 0, 0, PREVIEW_WIDTH, height, null);
        } finally {
          graphics.dispose();
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(scaled, "JPEG", bytes);
        return new ByteArrayResource(bytes.toByteArray());
      } finally {
        reader.dispose();
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
