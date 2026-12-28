package io.github.luigiiorio.jobfinder.problem;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** A problem written by a visitor, as the API shows it. */
record ReportedProblem(
        @Schema(example = "2027-01-04T10:15:00Z") Instant reportedAt,
        @Schema(description = "Where the visitor was. Null if it is not known", example = "/postings/1075") String page,
        @Schema(example = "The ad says hybrid, not remote") String message,
        @Schema(description = "Null if the visitor does not want an answer", example = "anna@example.com") String email) {

    static ReportedProblem from(ProblemReport report) {
        return new ReportedProblem(report.getReportedAt(), report.getPage(), report.getMessage(), report.getEmail());
    }
}
