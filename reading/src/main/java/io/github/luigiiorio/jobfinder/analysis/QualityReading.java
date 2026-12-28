package io.github.luigiiorio.jobfinder.analysis;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** What Claude answered about one posting of the quality check. Either facts or problem is null. */
@Entity
public class QualityReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long qualityPostingId;
    private String model;
    private String instructionsHash;
    private Instant readAt;
    @JdbcTypeCode(SqlTypes.JSON)
    private Facts facts;
    private String problem;
    private BigDecimal dollars;

    protected QualityReading() {
        // for JPA
    }

    public QualityReading(Long qualityPostingId, String model, String instructionsHash, Facts facts, String problem,
                          BigDecimal dollars, Instant now) {
        this.qualityPostingId = qualityPostingId;
        this.model = model;
        this.instructionsHash = instructionsHash;
        this.facts = facts;
        this.problem = problem;
        this.dollars = dollars;
        readAt = now;
    }

    public Long getQualityPostingId() {
        return qualityPostingId;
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
