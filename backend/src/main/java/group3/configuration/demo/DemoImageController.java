package group3.configuration.demo;

import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Exposes only indexed article images from the configured demo dataset. */
@Controller
@Profile("demo & !postgres")
@ConditionalOnProperty(name = "fashion.demo.dataset")
final class DemoImageController {
  private final DemoDataset dataset;

  DemoImageController(DemoDataset dataset) {
    this.dataset = dataset;
  }

  @GetMapping("/demo-images/{id}.jpg")
  ResponseEntity<Resource> image(@PathVariable String id) {
    return dataset.image(id)
        .map(path -> ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
            .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
            .<Resource>body(new FileSystemResource(path)))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }
}
