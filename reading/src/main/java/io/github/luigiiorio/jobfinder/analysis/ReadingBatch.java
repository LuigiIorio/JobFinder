package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Postings sent to Claude together. It is out from before it leaves until every answer is saved. */
@Entity
class ReadingBatch {

    enum Purpose {
        /** A block of old postings. */
        BLOCK,
        /** Postings read with older instructions, by command. */
        AGAIN,
        /** The new postings, after each download. */
        NEW
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String claudeId;
    @Enumerated(EnumType.STRING)
    private Purpose purpose;
    private Integer blockNumber;
    private Instant startedAt;
    private Instant finishedAt;
    private String problem;
    private BigDecimal dollars = BigDecimal.ZERO;
    private long inputTokens;
    private long cacheWriteTokens;
    private long cacheReadTokens;
    private long outputTokens;

    protected ReadingBatch() {
        // for JPA
    }

    /** @param blockNumber null if it is not for a block */
    ReadingBatch(Purpose purpose, Integer blockNumber, Instant now) {
        this.purpose = purpose;
        this.blockNumber = blockNumber;
        startedAt = now;
    }

    void arrived(String claudeId) {
        this.claudeId = claudeId;
    }

    void paid(TokenUsage usage, BigDecimal dollars) {
        this.dollars = this.dollars.add(dollars);
        inputTokens += usage.input();
        cacheWriteTokens += usage.cacheWrite();
        cacheReadTokens += usage.cacheRead();
        outputTokens += usage.output();
    }

    /** @param problem null if all went well */
    void finished(String problem, Instant now) {
        this.problem = problem;
        finishedAt = now;
    }

    Long getId() {
        return id;
    }

    /** Null: it is leaving, or nobody knows if it arrived. */
    String getClaudeId() {
        return claudeId;
    }

    Purpose getPurpose() {
        return purpose;
    }

    /** Null if it is not for a block. */
    Integer getBlockNumber() {
        return blockNumber;
    }

    Instant getStartedAt() {
        return startedAt;
    }

    boolean isFinished() {
        return finishedAt != null;
    }

    String getProblem() {
        return problem;
    }

    BigDecimal getDollars() {
        return dollars;
    }

    TokenUsage usage() {
        return new TokenUsage(inputTokens, cacheWriteTokens, cacheReadTokens, outputTokens);
    }
}
