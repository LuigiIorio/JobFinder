package io.github.luigiiorio.jobfinder.results;

import java.util.List;

import io.github.luigiiorio.jobfinder.analysis.AutomaticReading;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The page that explains the app. What can change with a setting is read from it, so the page always says the truth. */
@Controller
class HowItWorksController {

    private final List<String> syncTimes;
    private final AutomaticReading automaticReading;

    HowItWorksController(@Value("${jobfinder.sync.times}") List<String> syncTimes, AutomaticReading automaticReading) {
        this.syncTimes = syncTimes;
        this.automaticReading = automaticReading;
    }

    @GetMapping("/how-jobfinder-works")
    String howJobFinderWorks(Model model) {
        model.addAttribute("syncTimes", String.join(" and ", syncTimes));
        // Beta: the new jobs are collected, but nobody reads them until the automatic analysis is on
        model.addAttribute("beta", !automaticReading.isOn());
        return "how-jobfinder-works";
    }
}
