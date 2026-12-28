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

@Entity
@Table(name = "job_posting")
public class JobPosting {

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

    private int changes; // how many times there was something to tell the other services
    private int changesSent; // the last of them that was sent (Outbox)

    protected JobPosting() {
        // for JPA
    }

    public JobPosting(Company company, String externalId, PostingContent content, Instant now) {
        this.company = company;
        this.externalId = externalId;
        this.firstSeenAt = now;
        this.lastSeenAt = now;
        apply(content);
        changes++;
    }

    /**
     * The posting is still on the job board: take its latest data and reopen it if it was closed.
     *
     * @return true if the content changed or the posting was reopened
     */
    public boolean refresh(PostingContent content, Instant now) {
        boolean changed = !contentHash.equals(content.hash());
        boolean reopened = closedAt != null;
        if (changed || reopened || !hasSameDetails(content)) {
            changes++;
        }
        apply(content);
        lastSeenAt = now;
        closedAt = null;
        return changed || reopened;
    }

    /** The posting is no longer on the job board. It is closed, never deleted. */
    public void close(Instant now) {
        closedAt = now;
        changes++;
    }

    /** The site shows these too, but they do not make it another ad: Claude does not have to read it again. */
    private boolean hasSameDetails(PostingContent content) {
        return url.equals(content.url()) && publishedAt.equals(content.publishedAt()) && boardWorkMode == content.workMode();
    }

    public PostingMessage message() {
        return new PostingMessage(id, company.getId(), company.getName(), title, location, description, contentHash, url, boardWorkMode,
                publishedAt, firstSeenAt, lastSeenAt, closedAt);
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

    public int getChanges() {
        return changes;
    }
}
