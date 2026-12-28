package io.github.luigiiorio.jobfinder.login;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The page with the two buttons, Google and GitHub. */
@Controller
class LoginController {

    private final LoginProviders providers;

    LoginController(LoginProviders providers) {
        this.providers = providers;
    }

    /** @param problem why the last login did not work, null if there was none */
    @GetMapping("/login")
    String login(@AuthenticationPrincipal LoggedInAccount account, @RequestParam(required = false) String problem,
                 HttpServletRequest request, Model model) {
        if (account != null) {
            return "redirect:/";
        }
        model.addAttribute("buttons", providers.buttons());
        model.addAttribute("problem", problem);
        model.addAttribute("pending", PendingMark.of(request));
        return "login";
    }
}
