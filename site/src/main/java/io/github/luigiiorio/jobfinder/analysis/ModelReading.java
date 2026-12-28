package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** What one model answered about one posting, during a comparison. Either facts or problem is null. */
@Entity
@Table(name = "model_comparison")
public class ModelReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long jobPostingId;
    private String model;
    private String contentHash;
    private Instant readAt;
    @JdbcTypeCode(SqlTypes.JSON)
    private Facts facts;
    private String problem;
    private long inputTokens;
    private long cacheWriteTokens;
    private long cacheReadTokens;
    private long outputTokens;
    private BigDecimal dollars;

    protected ModelReading() {
        // for JPA
    }

    ModelReading(Long jobPostingId, String contentHash, ClaudeModel model, Facts facts, String problem,
                 TokenUsage tokens, Instant now) {
        this.jobPostingId = jobPostingId;
        this.contentHash = contentHash;
        this.model = model.id;
        this.facts = facts;
        this.problem = problem;
        this.readAt = now;
        inputTokens = tokens.input();
        cacheWriteTokens = tokens.cacheWrite();
        cacheReadTokens = tokens.cacheRead();
        outputTokens = tokens.output();
        dollars = tokens.dollars(model);
    }

    public Long getJobPostingId() {
        return jobPostingId;
    }

    public String getModel() {
        return model;
    }

    public Facts getFacts() {
        return facts;
    }

    public String getProblem() {
        return problem;
    }

    public BigDecimal getDollars() {
        return dollars;
    }
}
