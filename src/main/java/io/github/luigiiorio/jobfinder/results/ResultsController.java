package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import org.springframework.http.HttpStatus;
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

    ResultsController(ResultsService resultsService) {
        this.resultsService = resultsService;
    }

    /** @param days show only the jobs that are new in the last days */
    @GetMapping("/")
    String results(@RequestParam(required = false) Integer days, Model model) {
        model.addAttribute("page", resultsService.page(Instant.now(), days));
        model.addAttribute("choices", FilterChoices.all());
        return "results";
    }

    @GetMapping("/postings/{id}")
    String posting(@PathVariable Long id, Model model) {
        model.addAttribute("page", resultsService.posting(id, Instant.now())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "posting";
    }
}
