package io.github.luigiiorio.jobfinder.company;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/** A company as the collection says it is. If one of its ads arrived first, for a moment there is only the name. */
@Entity
public class Company {

    @Id
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private AtsType atsType;

    private String boardSlug;

    private Instant firstSyncedAt; // null if never synced
    private Instant lastSyncedAt; // null if never synced
    private Instant failingSince; // null while the sync works
    private Instant lastFailedAt;
    private Integer openings; // on its job board at the last sync, before leaving any out. Null if never counted
    private Instant switchedOffAt; // null while it is synced

    protected Company() {
        // for JPA
    }

    public void receive(CompanyMessage message) {
        name = message.name();
        atsType = message.atsType();
        boardSlug = message.boardSlug();
        firstSyncedAt = message.firstSyncedAt();
        lastSyncedAt = message.lastSyncedAt();
        failingSince = message.failingSince();
        lastFailedAt = message.lastFailedAt();
        openings = message.openings();
        switchedOffAt = message.switchedOffAt();
    }

    /** For how many full days the sync has been failing, 0 if it works. */
    public long daysFailing(Instant now) {
        return failingSince == null ? 0 : ChronoUnit.DAYS.between(failingSince, now);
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

    public Integer getOpenings() {
        return openings;
    }

    public Instant getSwitchedOffAt() {
        return switchedOffAt;
    }
}
