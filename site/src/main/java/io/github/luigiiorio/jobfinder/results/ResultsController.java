package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import io.github.luigiiorio.jobfinder.filter.VisitorFilters;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** The home page, with one card for each posting that passed, and the page of one posting. */
@Controller
class ResultsController {

    private final ResultsService resultsService;
    private final VisitorFilters visitorFilters;
    private final MarksService marks;
    private final ScanLine scanLine;
    private final boolean beta;

    ResultsController(ResultsService resultsService, VisitorFilters visitorFilters, MarksService marks,
                      ScanLine scanLine, @Value("${jobfinder.beta}") boolean beta) {
        this.resultsService = resultsService;
        this.visitorFilters = visitorFilters;
        this.marks = marks;
        this.scanLine = scanLine;
        this.beta = beta;
    }

    /**
     * @param days        show only the jobs that are new in the last days
     * @param number      which page of the list, from 1
     * @param filterError there if the filters just sent could not be saved
     * @param expired     there if what was just sent was refused, because the page was too old
     * @param marked      the job marked with the last click
     * @param account     null without a login
     */
    @GetMapping("/")
    String results(@RequestParam(required = false) Integer days, @RequestParam(name = "page", defaultValue = "1") int number,
                   @RequestParam(required = false) String filterError, @RequestParam(required = false) String expired,
                   @RequestParam(required = false) Long marked,
                   @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request, Model model) {
        model.addAttribute("page", resultsService.page(Instant.now(), days, number, visitorFilters.of(account, request), marks.of(account), marked));
        model.addAttribute("scanned", scanLine.inWords());
        model.addAttribute("beta", beta);
        model.addAttribute("choices", FilterChoices.all());
        model.addAttribute("filterError", filterError != null);
        model.addAttribute("expired", expired != null);
        return "results";
    }

    @GetMapping("/postings/{id}")
    String posting(@PathVariable Long id, @AuthenticationPrincipal LoggedInAccount account, HttpServletRequest request, Model model) {
        model.addAttribute("page", resultsService.posting(id, Instant.now(), visitorFilters.of(account, request), marks.of(account))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "posting";
    }
}
