package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The home page: the postings that passed, one card each. */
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
        return "results";
    }
}
