package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** A block of old postings, and how far it is: started, finished, checked by another model, approved by me. */
@Entity
class ReadingBlock {

    @Id
    private Integer number;
    private Instant startedAt;
    private BigDecimal maxDollars;
    private BigDecimal dollars = BigDecimal.ZERO;
    private int paidAnswers;
    private String stopped;
    private Instant finishedAt;
    private Instant checkedAt;
    private Instant approvedAt;

    protected ReadingBlock() {
        // for JPA
    }

    ReadingBlock(int number, BigDecimal maxDollars, Instant now) {
        this.number = number;
        this.maxDollars = maxDollars;
        startedAt = now;
    }

    /** Also when it goes on after a stop: the maximum is the one of the settings of today. */
    void running(BigDecimal maxDollars) {
        this.maxDollars = maxDollars;
        stopped = null;
    }

    void spent(BigDecimal dollars) {
        this.dollars = this.dollars.add(dollars);
    }

    void answered() {
        paidAnswers++;
    }

    void stopped(String reason) {
        stopped = reason;
    }

    void finished(Instant now) {
        finishedAt = now;
    }

    void checked(Instant now) {
        checkedAt = now;
    }

    void approved(Instant now) {
        approvedAt = now;
    }

    int getNumber() {
        return number;
    }

    BigDecimal getMaxDollars() {
        return maxDollars;
    }

    BigDecimal getDollars() {
        return dollars;
    }

    String getStopped() {
        return stopped;
    }

    boolean isFinished() {
        return finishedAt != null;
    }

    boolean isChecked() {
        return checkedAt != null;
    }

    boolean isApproved() {
        return approvedAt != null;
    }
}
