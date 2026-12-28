package io.github.luigiiorio.jobfinder.posting;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.company.Company;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;

// Only what changed is written: a sync and the result of a reading can touch the same posting at the same moment
@DynamicUpdate
@Entity
@Table(name = "job_posting")
public class JobPosting {

    /** Added to the version of a closed posting. */
    static final String CLOSED = " closed";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id")
    private Company company;

    private String externalId;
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
    private AnalysisStatus analysisStatus = AnalysisStatus.WAITING;
    private int analysisAttempts; // failed attempts on the current text
    private String analysisError; // null unless the last attempt failed
    private String sentVersion; // the last version sent to the reading (PostingOutbox), null if none

    protected JobPosting() {
        // for JPA
    }

    public JobPosting(Company company, String externalId, PostingContent content, Instant now) {
        this.company = company;
        this.externalId = externalId;
        this.firstSeenAt = now;
        this.lastSeenAt = now;
        apply(content);
    }

    /**
     * The posting is still on the job board: take its latest data and reopen it if it was closed.
     *
     * @return true if the content changed or the posting was reopened
     */
    public boolean refresh(PostingContent content, Instant now) {
        boolean changed = !contentHash.equals(content.hash());
        boolean reopened = closedAt != null;
        if (changed) {
            waitForAnalysis();
        }
        apply(content);
        lastSeenAt = now;
        closedAt = null;
        return changed || reopened;
    }

    /** The posting is no longer on the job board. It is closed, never deleted. */
    public void close(Instant now) {
        closedAt = now;
    }

    /** Only for the tests of the site: in the app the status comes with the result of the reading (AnalysisUpdater). */
    public void analysisDone() {
        analysisStatus = AnalysisStatus.DONE;
        analysisError = null;
    }

    /** The text is new: Claude has to read it, with all its attempts again. An older analysis stays until then. */
    private void waitForAnalysis() {
        analysisStatus = AnalysisStatus.WAITING;
        analysisAttempts = 0;
        analysisError = null;
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    private void apply(PostingContent content) {
        title = content.title();
        location = content.location();
        description = content.description();
        url = content.url();
        publishedAt = content.publishedAt();
        contentHash = content.hash();
        boardWorkMode = content.workMode();
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public String getExternalId() {
        return externalId;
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

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public WorkMode getBoardWorkMode() {
        return boardWorkMode;
    }

    public AnalysisStatus getAnalysisStatus() {
        return analysisStatus;
    }

    public int getAnalysisAttempts() {
        return analysisAttempts;
    }

    public String getAnalysisError() {
        return analysisError;
    }
}
