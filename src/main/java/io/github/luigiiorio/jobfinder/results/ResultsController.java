package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import io.github.luigiiorio.jobfinder.filter.FilterCookie;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** The home page, with one card for each posting that passed, and the page of one posting. */
@Controller
class ResultsController {

    private final ResultsService resultsService;
    private final FilterCookie filterCookie;

    ResultsController(ResultsService resultsService, FilterCookie filterCookie) {
        this.resultsService = resultsService;
        this.filterCookie = filterCookie;
    }

    /**
     * @param days        show only the jobs that are new in the last days
     * @param filterError there if the filters just sent could not be saved
     * @param filters     the filters kept by the browser
     */
    @GetMapping("/")
    String results(@RequestParam(required = false) Integer days, @RequestParam(required = false) String filterError,
                   @CookieValue(name = FilterCookie.NAME, required = false) String filters, Model model) {
        model.addAttribute("page", resultsService.page(Instant.now(), days, filterCookie.read(filters)));
        model.addAttribute("choices", FilterChoices.all());
        model.addAttribute("filterError", filterError != null);
        return "results";
    }

    @GetMapping("/postings/{id}")
    String posting(@PathVariable Long id, @CookieValue(name = FilterCookie.NAME, required = false) String filters, Model model) {
        model.addAttribute("page", resultsService.posting(id, Instant.now(), filterCookie.read(filters))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "posting";
    }
}
