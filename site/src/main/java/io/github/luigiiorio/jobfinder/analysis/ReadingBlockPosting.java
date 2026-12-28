package io.github.luigiiorio.jobfinder.analysis;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** One posting of a block. The list is decided when the block starts: what arrives later is not in it. */
@Entity
class ReadingBlockPosting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Integer blockNumber;
    private Long jobPostingId;
    @Enumerated(EnumType.STRING)
    private Allowance.Outcome outcome;
    private String sampleHash;

    protected ReadingBlockPosting() {
        // for JPA
    }

    ReadingBlockPosting(int blockNumber, Long jobPostingId) {
        this.blockNumber = blockNumber;
        this.jobPostingId = jobPostingId;
    }

    void tried(Allowance.Outcome outcome) {
        this.outcome = outcome;
    }

    void inTheSample(String contentHash) {
        sampleHash = contentHash;
    }

    Long getJobPostingId() {
        return jobPostingId;
    }

    /** Null: still to read. */
    Allowance.Outcome getOutcome() {
        return outcome;
    }

    /** The text the other model reads. Null: this posting is not in the sample. */
    String getSampleHash() {
        return sampleHash;
    }
}
