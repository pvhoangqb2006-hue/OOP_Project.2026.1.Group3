package group3.web;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum PreviewScreen {
  SHOP("/", false),
  PRODUCT("/product", false),
  FAVORITES("/favorites", false),
  CART("/cart", false),
  LOGIN("/login", false),
  REGISTER("/register", false),
  CHECKOUT("/checkout", true),
  ACCOUNT("/account", true),
  ORDERS("/orders", true),
  ORDER("/order", true),
  CONFIRMATION("/confirmation", true),
  REFUNDS("/refunds", true),
  PROBLEM("/product?id=missing-preview-product", false);

  private final String path;
  private final boolean requiresCustomer;

  PreviewScreen(String path, boolean requiresCustomer) {
    this.path = path;
    this.requiresCustomer = requiresCustomer;
  }

  public String path() {
    return path;
  }

  public boolean requiresCustomer() {
    return requiresCustomer;
  }

  public String argument() {
    return name().toLowerCase(Locale.ROOT);
  }

  public static PreviewScreen parse(String value) {
    try {
      return valueOf(value.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException error) {
      throw new IllegalArgumentException("Unknown screen " + value + ". Choose " + choices());
    }
  }

  public static String choices() {
    return Arrays.stream(values()).map(PreviewScreen::argument).collect(Collectors.joining(", "));
  }
}
