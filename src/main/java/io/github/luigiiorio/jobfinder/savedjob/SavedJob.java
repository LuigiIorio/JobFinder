package io.github.luigiiorio.jobfinder.savedjob;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A job marked by a user. It knows only the number of the posting: the ads are of another part of the app. */
@Entity
@Table(name = "saved_job")
public class SavedJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long accountId;
    private Long jobPostingId;
    @Enumerated(EnumType.STRING)
    private SavedJobStatus status;
    private Instant savedAt;

    protected SavedJob() {
        // for JPA: the rows are written by SavedJobRepository.mark
    }

    public Long getJobPostingId() {
        return jobPostingId;
    }

    public SavedJobStatus getStatus() {
        return status;
    }

    public Instant getSavedAt() {
        return savedAt;
    }
}
