package io.github.luigiiorio.jobfinder.problem;

import java.util.List;

import io.github.luigiiorio.jobfinder.apidocs.ApiDocs;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Problems")
class ReportedProblemsController {

    private final ProblemReportService reports;

    ReportedProblemsController(ProblemReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/problem-reports")
    @Operation(summary = "List the problems reported by the visitors", description = "What the visitors wrote in \"Report a problem\", newest first.")
    @SecurityRequirement(name = ApiDocs.PASSWORD)
    List<ReportedProblem> reported() {
        return reports.newestFirst().stream().map(ReportedProblem::from).toList();
    }
}
