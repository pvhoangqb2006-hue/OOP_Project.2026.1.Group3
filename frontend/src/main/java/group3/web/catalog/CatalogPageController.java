package group3.web.catalog;

import group3.web.view.StoreLayoutView;
import group3.web.view.StorePageRenderer;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
class CatalogPageController {
  private final CatalogPageAssembler pages;
  private final StorePageRenderer renderer;

  CatalogPageController(CatalogPageAssembler pages, StorePageRenderer renderer) {
    this.pages = pages;
    this.renderer = renderer;
  }

  @GetMapping("/product")
  String product(
      @RequestParam String id,
      @RequestParam(required = false) String sku,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String rec,
      @RequestParam(defaultValue = "0") int photo,
      @ModelAttribute(value = "layout", binding = false) StoreLayoutView layout,
      HttpSession session,
      Model model) {
    return renderer.render(pages.product(id, sku, size, rec, photo, layout, session), model);
  }
}
