package io.github.luigiiorio.jobfinder.visit;

import java.time.Instant;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The private page with the numbers: only the administrator opens it (SecurityConfiguration). */
@Controller
class VisitsPageController {

    private final VisitService visits;

    VisitsPageController(VisitService visits) {
        this.visits = visits;
    }

    @GetMapping("/visits")
    String visits(Model model) {
        VisitReport report = visits.report(Instant.now());
        model.addAttribute("report", report);
        model.addAttribute("most", report.days().stream().mapToInt(day -> day.numbers().visitors()).max().orElse(0));
        return "visits";
    }
}
