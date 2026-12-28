package io.github.luigiiorio.jobfinder.posting;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.company.Company;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** The copy of an ad: the original belongs to the collection, and the number is the same. */
@Entity
@Table(name = "job_posting")
public class JobPosting {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id")
    private Company company;

    private String title;
    private String location;
    private String description;
    private String url;
    private String contentHash;
    private Instant publishedAt;
    private Instant firstSeenAt;
    private Instant lastSeenAt;
    private Instant closedAt; // null while the posting is open
    @Enumerated(EnumType.STRING)
    private WorkMode boardWorkMode; // null if the job board does not say it

    @Enumerated(EnumType.STRING)
    private AnalysisStatus analysisStatus = AnalysisStatus.WAITING; // about the text above

    protected JobPosting() {
        // for JPA
    }

    public JobPosting(Long id) {
        this.id = id;
    }

    public void receive(PostingMessage message, Company company) {
        this.company = company;
        title = message.title();
        location = message.location();
        description = message.description();
        url = message.url();
        contentHash = message.contentHash();
        publishedAt = message.publishedAt();
        firstSeenAt = message.firstSeenAt();
        lastSeenAt = message.lastSeenAt();
        closedAt = message.closedAt();
        boardWorkMode = message.boardWorkMode();
    }

    public void setAnalysisStatus(AnalysisStatus analysisStatus) {
        this.analysisStatus = analysisStatus;
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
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

    public String getUrl() {
        return url;
    }

    public String getContentHash() {
        return contentHash;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getFirstSeenAt() {
        return firstSeenAt;
    }

    /** When it was last on the job board. An open ad is there at every sync that works, so the last one of its company counts. */
    public Instant getLastSeenAt() {
        return isOpen() && company.getLastSyncedAt() != null ? company.getLastSyncedAt() : lastSeenAt;
    }

    public WorkMode getBoardWorkMode() {
        return boardWorkMode;
    }

    public AnalysisStatus getAnalysisStatus() {
        return analysisStatus;
    }
}
