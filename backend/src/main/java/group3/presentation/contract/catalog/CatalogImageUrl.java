package group3.presentation.contract.catalog;

import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.util.StdConverter;

/** Share the same image URLs between public JSON responses and the storefront. */
@Component
public final class CatalogImageUrl extends StdConverter<String, String> {
  public static final String PATH = "/api/v1/catalog/images/";
  private final Pattern localImage;

  public CatalogImageUrl(
      @Value("${fashion.catalog.image-base-url:}") String base,
      @Value("${fashion.catalog.image-directory:}") String directory) {
    String prefix = base.strip();
    if (!prefix.endsWith("/")) prefix += "/";
    // Only translate the configured import source and the dataset's exact shard/ID layout.
    localImage = directory.isBlank() || base.isBlank() ? null
        : Pattern.compile(Pattern.quote(prefix) + "images/([0-9]{3})/([0-9]{10})\\.jpg");
  }

  @Override
  public String convert(String url) {
    return browserImage(url, false);
  }

  public String browserImage(String url, boolean thumbnail) {
    if (localImage == null || url == null) return url;
    var match = localImage.matcher(url);
    if (!match.matches() || !match.group(2).startsWith(match.group(1))) return url;
    return PATH + match.group(2) + ".jpg" + (thumbnail ? "?thumbnail=true" : "");
  }
}
