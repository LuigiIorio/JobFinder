package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;

/** An open posting with its facts. status WAITING: the text changed, and these are the facts of the old one. */
public record AnalyzedJob(String company, String title, String location, String url, AnalysisStatus status,
                          Instant analyzedAt, Facts facts) {

    static AnalyzedJob of(Analysis analysis) {
        JobPosting posting = analysis.getJobPosting();
        return new AnalyzedJob(posting.getCompany().getName(), posting.getTitle(), posting.getLocation(),
                posting.getUrl(), posting.getAnalysisStatus(), analysis.getAnalyzedAt(), analysis.facts());
    }
}
