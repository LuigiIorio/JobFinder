package io.github.luigiiorio.jobfinder.analysis;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** One posting of a batch, and what happened to it. */
@Entity
class ReadingBatchPosting {

    enum Outcome {
        /** Its facts are saved. */
        READ,
        /** Paid, but the answer cannot be used. */
        FAILED,
        /** Paid, but the company changed the text while Claude was reading: the new text is still to read. */
        CHANGED,
        /** Claude did not read it (expired, broken or never arrived): nothing paid, still to read. */
        NO_ANSWER
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long batchId;
    private Long postingId;
    private String contentHash;
    @Enumerated(EnumType.STRING)
    private Outcome outcome;

    protected ReadingBatchPosting() {
        // for JPA
    }

    ReadingBatchPosting(Long batchId, Reading reading) {
        this.batchId = batchId;
        postingId = reading.getPostingId();
        contentHash = reading.getContentHash();
    }

    void ended(Outcome outcome) {
        this.outcome = outcome;
    }

    /** How Claude calls it: the answers arrive in any order. */
    String customId() {
        return "batch-" + batchId + "-ad-" + postingId;
    }

    Long getId() {
        return id;
    }

    Long getPostingId() {
        return postingId;
    }

    String getContentHash() {
        return contentHash;
    }

    /** Null: its answer is not saved yet. */
    Outcome getOutcome() {
        return outcome;
    }
}
