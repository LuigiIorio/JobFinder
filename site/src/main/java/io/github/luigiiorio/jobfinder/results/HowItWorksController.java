package io.github.luigiiorio.jobfinder.results;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The page that explains the app. What can change with a setting is read from it, so the page always says the truth. */
@Controller
class HowItWorksController {

    private final List<String> syncTimes;
    private final boolean beta;

    HowItWorksController(@Value("${jobfinder.sync.times}") List<String> syncTimes, @Value("${jobfinder.beta}") boolean beta) {
        this.syncTimes = syncTimes;
        this.beta = beta;
    }

    @GetMapping("/how-jobfinder-works")
    String howJobFinderWorks(Model model) {
        model.addAttribute("syncTimes", String.join(" and ", syncTimes));
        model.addAttribute("beta", beta);
        return "how-jobfinder-works";
    }
}
