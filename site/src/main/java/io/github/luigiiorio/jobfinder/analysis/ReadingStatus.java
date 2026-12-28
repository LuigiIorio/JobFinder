package io.github.luigiiorio.jobfinder.analysis;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/** How the reading of an ad is, and which version of its text this is about. It can be here before the ad. */
@Entity
public class ReadingStatus {

    @Id
    private Long postingId;

    private String contentHash;

    @Enumerated(EnumType.STRING)
    private AnalysisStatus status;

    protected ReadingStatus() {
        // for JPA
    }

    public ReadingStatus(Long postingId, String contentHash, AnalysisStatus status) {
        this.postingId = postingId;
        this.contentHash = contentHash;
        this.status = status;
    }

    public boolean isAbout(JobPosting posting) {
        return contentHash.equals(posting.getContentHash());
    }

    public AnalysisStatus getStatus() {
        return status;
    }
}
