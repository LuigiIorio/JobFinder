package io.github.luigiiorio.jobfinder.filter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

/** Saves the filters of a visitor in their browser. */
@Controller
class FilterController {

    private final FilterCookie filterCookie;

    FilterController(FilterCookie filterCookie) {
        this.filterCookie = filterCookie;
    }

    @PostMapping("/filters")
    String save(@ModelAttribute FilterForm form, HttpServletRequest request, HttpServletResponse response) {
        if (form.impossibleYears()) {
            return "redirect:/?filterError";
        }
        response.addHeader(HttpHeaders.SET_COOKIE, filterCookie.write(form, request.isSecure()).toString());
        return "redirect:/";
    }
}
