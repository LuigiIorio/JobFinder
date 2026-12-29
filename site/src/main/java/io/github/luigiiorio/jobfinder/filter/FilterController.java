package io.github.luigiiorio.jobfinder.filter;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

/** Saves the filters of a visitor: in their account, or in their browser without a login. */
@Controller
class FilterController {

    private final VisitorFilters visitorFilters;

    FilterController(VisitorFilters visitorFilters) {
        this.visitorFilters = visitorFilters;
    }

    /** @param days the period chosen in the list, null for all: it stays as it is */
    @PostMapping("/filters")
    String save(@ModelAttribute FilterSettings filters, @RequestParam(required = false) Integer days, @AuthenticationPrincipal LoggedInAccount account,
                HttpServletRequest request, HttpServletResponse response) {
        visitorFilters.save(filters, account, request, response);
        UriComponentsBuilder address = UriComponentsBuilder.fromPath("/").encode();
        filters.asParameters().forEach(address::queryParam);
        return "redirect:" + address.queryParamIfPresent("days", Optional.ofNullable(days)).toUriString();
    }
}
