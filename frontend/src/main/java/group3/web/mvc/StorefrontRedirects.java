package group3.web.mvc;

import java.util.Set;

public final class StorefrontRedirects {
  private static final Set<String> PATHS =
      Set.of("/", "/shop", "/product", "/favorites", "/cart", "/checkout", "/account", "/orders",
          "/order", "/refunds", "/register", "/login");

  private StorefrontRedirects() {}

  public static String destination(String value) {
    if (value == null || value.contains("\r") || value.contains("\n") || value.contains("\\")) {
      return "/";
    }
    int query = value.indexOf('?');
    String path = query < 0 ? value : value.substring(0, query);
    return PATHS.contains(path) ? value : "/";
  }
}
