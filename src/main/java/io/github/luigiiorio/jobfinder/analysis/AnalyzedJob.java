package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.swagger.v3.oas.annotations.media.Schema;

/** An open posting with its facts. */
public record AnalyzedJob(
        @Schema(example = "Acme") String company,
        @Schema(example = "Backend Engineer (Java)") String title,
        @Schema(description = "As the company wrote it", example = "Berlin, Germany") String location,
        @Schema(description = "The original ad", example = "https://job-boards.greenhouse.io/acme/jobs/1234567") String url,
        @Schema(description = "WAITING: the text changed, and these are the facts of the old one", example = "DONE")
        AnalysisStatus status,
        @Schema(example = "2026-12-27T11:05:42Z") Instant analyzedAt,
        Facts facts) {

    static AnalyzedJob of(Analysis analysis) {
        JobPosting posting = analysis.getJobPosting();
        return new AnalyzedJob(posting.getCompany().getName(), posting.getTitle(), posting.getLocation(),
                posting.getUrl(), posting.getAnalysisStatus(), analysis.getAnalyzedAt(), analysis.facts());
    }
}
