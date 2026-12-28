package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.JobPosting;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** A posting of the quality check, with a copy of its text: it never changes, even if the posting does. */
@Entity
public class QualityPosting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long jobPostingId;
    private String title;
    private String location;
    private String description;
    private String contentHash;
    private Instant addedAt;

    protected QualityPosting() {
        // for JPA
    }

    public QualityPosting(JobPosting posting, Instant now) {
        jobPostingId = posting.getId();
        title = posting.getTitle();
        location = posting.getLocation();
        description = posting.getDescription();
        contentHash = posting.getContentHash();
        addedAt = now;
    }

    JobText text() {
        return JobText.of(title, location, description);
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getLocation() {
        return location;
    }

    public String getDescription() {
        return description;
    }

    public Long getJobPostingId() {
        return jobPostingId;
    }

    public String getContentHash() {
        return contentHash;
    }
}
