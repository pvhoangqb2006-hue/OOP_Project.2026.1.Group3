package group3.web;

import java.util.Arrays;

/** Starts the storefront on the chosen screen with temporary demo data. */
public final class WebPreview {
  private WebPreview() {}

  public static void main(String[] args) throws Exception {
    if (Arrays.asList(args).contains("--help") || Arrays.asList(args).contains("-h")) {
      System.out.println("WebPreview [screen] [--port NUMBER] [--no-browser]");
      System.out.println("Screens: " + PreviewScreen.choices());
      return;
    }
    boolean hasScreen = args.length > 0 && !args[0].startsWith("-");
    PreviewScreen screen = hasScreen ? PreviewScreen.parse(args[0]) : PreviewScreen.SHOP;
    demo.launch(hasScreen ? Arrays.copyOfRange(args, 1, args.length) : args, screen);
  }
}
