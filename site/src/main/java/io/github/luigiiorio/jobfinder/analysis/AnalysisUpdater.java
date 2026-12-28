package io.github.luigiiorio.jobfinder.analysis;

import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Brings the results of the reading to the tables that the site shows. */
@Component
public class AnalysisUpdater {

    private final AnalysisRepository analysisRepository;
    private final JobPostingRepository jobPostingRepository;

    AnalysisUpdater(AnalysisRepository analysisRepository, JobPostingRepository jobPostingRepository) {
        this.analysisRepository = analysisRepository;
        this.jobPostingRepository = jobPostingRepository;
    }

    /** If the posting has a newer text than the message, its status stays WAITING: only the facts are updated. */
    @Transactional
    public void receive(ReadingMessage reading) {
        jobPostingRepository.updateAnalysisStatus(reading.postingId(), reading.contentHash(), reading.status(),
                reading.attempts(), reading.error());
        if (reading.facts() != null) {
            Analysis analysis = analysisRepository.findByJobPostingId(reading.postingId())
                    .orElseGet(() -> new Analysis(jobPostingRepository.getReferenceById(reading.postingId())));
            analysis.update(reading);
            analysisRepository.save(analysis);
        }
    }
}
