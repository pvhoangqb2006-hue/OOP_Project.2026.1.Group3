package group3.web;

import group3.web.view.StoreLayoutAssembler;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(basePackageClasses = StoreLayout.class)
class StoreLayout {
    private final StoreLayoutAssembler layouts;

    StoreLayout(StoreLayoutAssembler layouts) {
        this.layouts = layouts;
    }

    @ModelAttribute
    void layout(HttpServletRequest request, Model model) {
        if ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod())) {
            model.addAttribute("layout", layouts.assemble(
                request.getRequestURI(), request.getQueryString(), request.getParameter("dept")));
        }
    }

    static String page(Model model, String screen) {
        model.addAttribute("screen", screen);
        model.addAttribute("pages", switch (screen) {
            case "shop", "favorites" -> "catalog";
            case "auth", "account" -> "account";
            default -> "commerce";
        });
        return "store";
    }
}
