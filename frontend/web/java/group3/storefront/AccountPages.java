package group3.storefront;

import group3.presentation.contract.account.*;
import group3.presentation.http.account.AccountController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class AccountPages {
    private final AccountController accounts;
    AccountPages(AccountController accounts) { this.accounts = accounts; }

    @GetMapping({"/login", "/register"})
    String auth(HttpServletRequest request, @RequestParam(defaultValue="") String next, Model model) {
        model.addAttribute("register", request.getRequestURI().equals("/register"));
        model.addAttribute("next", "checkout".equals(next) ? "checkout" : "");
        return StoreLayout.page(model, "auth");
    }

    @PostMapping("/register")
    String register(@RequestParam String fullName, @RequestParam String email, @RequestParam String phone,
                    @RequestParam String password, @RequestParam String confirm, @RequestParam(defaultValue="") String next,
                    HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirect) {
        if (!password.equals(confirm)) throw new IllegalArgumentException("Passwords do not match.");
        accounts.register(new RegisterRequest(email, password, fullName, phone));
        return login(email, password, next, request, response, redirect);
    }

    @PostMapping("/login")
    String login(@RequestParam String email, @RequestParam String password, @RequestParam(defaultValue="") String next,
                 HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirect) {
        accounts.login(new LoginRequest(email, password), request, response);
        return "checkout".equals(next) && accounts.me().role() == group3.domain.account.Role.CUSTOMER
                ? "redirect:/checkout" : "redirect:/";
    }

    @PostMapping("/logout")
    String logout(HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirect) {
        accounts.logout(request, response);
        return "redirect:/";
    }

    @GetMapping("/account")
    String account(Model model) { return StoreLayout.page(model, "account"); }

    @PostMapping("/account/profile")
    String profile(@RequestParam String fullName, @RequestParam String phone, RedirectAttributes redirect) {
        accounts.profile(new UpdateProfileRequest(fullName, phone));
        redirect.addFlashAttribute("notice", "Profile details updated.");
        return "redirect:/account";
    }

    @PostMapping("/account/password")
    String password(@RequestParam String oldPassword, @RequestParam String password, @RequestParam String confirm,
                    HttpServletRequest request, RedirectAttributes redirect) {
        if (!password.equals(confirm)) throw new IllegalArgumentException("New passwords do not match.");
        accounts.changePassword(new ChangePasswordRequest(oldPassword, password), request);
        redirect.addFlashAttribute("notice", "Password changed successfully.");
        return "redirect:/account";
    }
}
