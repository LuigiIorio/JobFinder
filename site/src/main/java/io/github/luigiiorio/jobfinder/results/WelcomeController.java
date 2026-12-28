package io.github.luigiiorio.jobfinder.results;

import java.time.Duration;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.util.WebUtils;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.filter.VisitorFilters;

/**
 * The top of the home page, that explains the site with an example. It is there until the visitor closes it or chooses a filter, and
 * the browser remembers it. Who has an account knows the site already.
 */
@Controller
class WelcomeController {

    private static final String CLOSED = "welcome";
    private static final Duration KEPT_FOR = Duration.ofDays(365);

    static boolean isWelcome(LoggedInAccount account, HttpServletRequest request) {
        return account == null && WebUtils.getCookie(request, CLOSED) == null && !VisitorFilters.wereChosen(request);
    }

    @PostMapping("/welcome/close")
    String close(HttpServletRequest request, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(CLOSED, "closed").path("/").maxAge(KEPT_FOR)
                .httpOnly(true).sameSite("Lax").secure(request.isSecure()).build().toString());
        return "redirect:/";
    }
}
