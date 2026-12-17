package group3.web.view;

import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

@Component
public final class StorePageRenderer {
  public String render(StorePage page, Model model) {
    PageView view = page.view();
    model.addAttribute("page", page);
    model.addAttribute("pages", view.template());
    model.addAttribute("screen", view.fragment());
    return "store";
  }
}
