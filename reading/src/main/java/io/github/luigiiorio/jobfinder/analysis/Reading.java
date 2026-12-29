package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.PostingMessage;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A posting in the list of the reading: the text as it arrived, how far its reading is, and what Claude found.
 * There is one row for each posting, so the same message received twice cannot make Claude read, and be paid, twice.
 */
@Entity
public class Reading {

    @Id
    private Long postingId;
    private String company;
    private String title;
    private String location;
    private String description;
    private String contentHash;
    private String url;
    @Enumerated(EnumType.STRING)
    private WorkMode boardWorkMode; // null if the job board does not say it
    private Instant publishedAt;
    private boolean open;

    @Enumerated(EnumType.STRING)
    private AnalysisStatus status = AnalysisStatus.WAITING;
    private int attempts; // failed attempts on this text
    private String error; // null unless the last attempt failed

    private String readHash; // the text the facts are about: it can be older than contentHash
    @JdbcTypeCode(SqlTypes.JSON)
    private Facts facts;
    private String model;
    private String instructionsHash;
    private Instant readAt;

    private int results; // how many times something came out of a reading
    private int resultsSent; // the last of them that was sent

    protected Reading() {
        // for JPA
    }

    Reading(PostingMessage posting) {
        postingId = posting.id();
        contentHash = posting.contentHash();
        receive(posting);
    }

    /** A text already in the list changes nothing. A new one has to be read, with all its attempts again. The old facts stay until then. */
    final void receive(PostingMessage posting) {
        if (!contentHash.equals(posting.contentHash())) {
            status = AnalysisStatus.WAITING;
            attempts = 0;
            error = null;
        }
        company = posting.company();
        title = posting.title();
        location = posting.location();
        description = posting.description();
        contentHash = posting.contentHash();
        url = posting.url();
        boardWorkMode = posting.boardWorkMode();
        publishedAt = posting.publishedAt();
        open = posting.open();
    }

    /** @param textHash the text that was read. If a new one arrived in the meantime, that one still waits */
    void done(String textHash, Facts facts, String model, String instructionsHash, Instant now) {
        if (contentHash.equals(textHash)) {
            status = AnalysisStatus.DONE;
            error = null;
        }
        readHash = textHash;
        this.facts = facts;
        this.model = model;
        this.instructionsHash = instructionsHash;
        readAt = now;
        results++;
    }

    /** The same reading, with a mistake corrected by us: when, by whom and with which instructions it was read stay. */
    void corrected(Facts facts) {
        this.facts = facts;
        results++;
    }

    /** Counts one more failed attempt. After the last one the app stops trying until the text changes. */
    void failed(String textHash, String error, int maxAttempts) {
        if (!contentHash.equals(textHash)) {
            return; // the attempt was on a text that is not there any more
        }
        attempts++;
        this.error = error;
        if (attempts >= maxAttempts) {
            status = AnalysisStatus.FAILED;
        }
        results++;
    }

    /** After a failure that was our fault: Claude reads this text once more. If that fails too, it is over again. */
    void oneMoreTry(int maxAttempts) {
        status = AnalysisStatus.WAITING;
        attempts = maxAttempts - 1;
    }

    /** Open, and with a text that nobody read with these instructions: a new one, or one read with older instructions. */
    boolean isToRead(String instructionsOfToday) {
        return open && (status == AnalysisStatus.WAITING || status == AnalysisStatus.DONE && !instructionsOfToday.equals(instructionsHash));
    }

    ReadingMessage message() {
        return new ReadingMessage(postingId, contentHash, status, readHash, facts, model, instructionsHash, readAt);
    }

    /** Are these facts about the text of today? */
    boolean isReadAsItIsNow() {
        return contentHash.equals(readHash);
    }

    Long getPostingId() {
        return postingId;
    }

    public String getCompany() {
        return company;
    }

    String getTitle() {
        return title;
    }

    String getLocation() {
        return location;
    }

    WorkMode getBoardWorkMode() {
        return boardWorkMode;
    }

    String getDescription() {
        return description;
    }

    String getContentHash() {
        return contentHash;
    }

    public String getUrl() {
        return url;
    }

    boolean isOpen() {
        return open;
    }

    AnalysisStatus getStatus() {
        return status;
    }

    int getAttempts() {
        return attempts;
    }

    String getError() {
        return error;
    }

    String getReadHash() {
        return readHash;
    }

    /** Null if it was never read. */
    Facts getFacts() {
        return facts;
    }

    int getResults() {
        return results;
    }
}
