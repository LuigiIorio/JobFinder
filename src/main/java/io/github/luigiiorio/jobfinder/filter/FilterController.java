package io.github.luigiiorio.jobfinder.filter;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

/** Saves the filters of a visitor: in their account, or in their browser without a login. */
@Controller
class FilterController {

    private final VisitorFilters visitorFilters;

    FilterController(VisitorFilters visitorFilters) {
        this.visitorFilters = visitorFilters;
    }

    @PostMapping("/filters")
    String save(@ModelAttribute FilterForm form, @AuthenticationPrincipal LoggedInAccount account,
                HttpServletRequest request, HttpServletResponse response) {
        if (form.impossibleYears()) {
            return "redirect:/?filterError";
        }
        visitorFilters.save(form, account, request, response);
        return "redirect:/";
    }
}
