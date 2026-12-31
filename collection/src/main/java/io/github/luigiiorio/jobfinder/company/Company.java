package io.github.luigiiorio.jobfinder.company;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** A company whose job board we check. The list is inserted by Flyway migrations. */
@Entity
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private AtsType atsType;

    private String boardSlug;

    private Instant firstSyncedAt; // null if never synced
    private Instant lastSyncedAt; // null if never synced
    private Instant failingSince; // null while the sync works
    private Instant lastFailedAt;
    private int failedAttempts; // since the last scheduled sync time
    private Instant switchedOffAt; // null while it is synced. After that only somebody can switch it on again
    private Integer openings; // on its job board at the last sync, before leaving any out. Null if never counted
    private int changes; // how many times there was something to tell the site
    private int changesSent; // the last of them that was sent (Outbox)

    protected Company() {
        // for JPA
    }

    /**
     * True if the company is switched on, was not synced since the last scheduled sync time and still has attempts left.
     *
     * @param syncTime the most recent scheduled sync time
     */
    public boolean needsSync(Instant syncTime, int maxAttempts) {
        boolean upToDate = lastSyncedAt != null && openings != null && !lastSyncedAt.isBefore(syncTime);
        return !isSwitchedOff() && !upToDate && failedAttemptsSince(syncTime) < maxAttempts;
    }

    /** @param found all the openings on the job board, before leaving any out */
    public void syncSucceeded(Instant now, int found) {
        openings = found;
        if (firstSyncedAt == null) {
            firstSyncedAt = now;
        }
        lastSyncedAt = now;
        failingSince = null;
        lastFailedAt = null;
        failedAttempts = 0;
        changes++;
    }

    /**
     * Its job board sends an empty list, and before it did not. It can be a mistake, so this is not a good sync: the company is still
     * behind, and the next start (within an hour) asks again. If the list is still empty it is true (hadNoOpenings).
     */
    public void openingsGone() {
        openings = 0;
        changes++;
    }

    /** At the last answer of its job board. */
    public boolean hadNoOpenings() {
        return openings != null && openings == 0;
    }

    /** Counts one more failed attempt. The count starts again after each scheduled sync time. */
    public void syncFailed(Instant now, Instant syncTime) {
        failedAttempts = failedAttemptsSince(syncTime) + 1;
        lastFailedAt = now;
        if (failingSince == null) {
            failingSince = now;
        }
        changes++;
    }

    /** Its job board is not there any more. */
    public void switchOff(Instant now) {
        switchedOffAt = now;
        changes++;
    }

    public CompanyMessage message() {
        return new CompanyMessage(id, name, atsType, boardSlug, firstSyncedAt, lastSyncedAt, failingSince, lastFailedAt, openings,
                switchedOffAt);
    }

    /** For how many full days the sync has been failing, 0 if it works. */
    public long daysFailing(Instant now) {
        return failingSince == null ? 0 : ChronoUnit.DAYS.between(failingSince, now);
    }

    /** A company that was never synced is not behind: it was just added. */
    public boolean isBehindBy(Duration time, Instant now) {
        return lastSyncedAt != null && lastSyncedAt.isBefore(now.minus(time));
    }

    private int failedAttemptsSince(Instant syncTime) {
        return lastFailedAt == null || lastFailedAt.isBefore(syncTime) ? 0 : failedAttempts;
    }

    public boolean isSwitchedOff() {
        return switchedOffAt != null;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public AtsType getAtsType() {
        return atsType;
    }

    public String getBoardSlug() {
        return boardSlug;
    }

    public Instant getFirstSyncedAt() {
        return firstSyncedAt;
    }

    public Instant getLastSyncedAt() {
        return lastSyncedAt;
    }

    public Instant getFailingSince() {
        return failingSince;
    }

    public Instant getLastFailedAt() {
        return lastFailedAt;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public Integer getOpenings() {
        return openings;
    }

    public int getChanges() {
        return changes;
    }
}
