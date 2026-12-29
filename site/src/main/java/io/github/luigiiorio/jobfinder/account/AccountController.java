package io.github.luigiiorio.jobfinder.account;

import jakarta.servlet.http.HttpServletRequest;
import io.github.luigiiorio.jobfinder.problem.ProblemReportService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The page of the account, its deletion, and the privacy page, which says what is saved. */
@Controller
class AccountController {

    private final AccountService accounts;
    private final ProblemReportService reports;

    AccountController(AccountService accounts, ProblemReportService reports) {
        this.reports = reports;
        this.accounts = accounts;
    }

    @GetMapping("/account")
    String account(@AuthenticationPrincipal LoggedInAccount account, Model model) {
        model.addAttribute("details", accounts.details(account.id()).orElseThrow());
        return "account";
    }

    @PostMapping("/account/delete")
    String delete(@AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request) {
        accounts.delete(account.id());
        request.getSession().invalidate();
        return "redirect:/privacy?deleted";
    }

    /** @param deleted there right after an account was deleted */
    @GetMapping("/privacy")
    String privacy(@RequestParam(required = false) String deleted, Model model) {
        model.addAttribute("deleted", deleted != null);
        model.addAttribute("monthsKept", accounts.getMonthsKept());
        model.addAttribute("reportMonthsKept", reports.getMonthsKept());
        return "privacy";
    }
}
