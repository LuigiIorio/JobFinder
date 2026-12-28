package io.github.luigiiorio.jobfinder.quality;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** What I say about one fact of one posting of the quality check. */
@Entity
public class QualityJudgment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long qualityPostingId;
    @Enumerated(EnumType.STRING)
    private JudgedFact fact;
    private List<String> answer;
    private boolean sawClaude;
    private Instant judgedAt;

    protected QualityJudgment() {
        // for JPA
    }

    QualityJudgment(Long qualityPostingId, JudgedFact fact) {
        this.qualityPostingId = qualityPostingId;
        this.fact = fact;
    }

    void answer(List<String> answer, boolean sawClaude, Instant now) {
        this.answer = List.copyOf(answer);
        this.sawClaude = sawClaude;
        judgedAt = now;
    }

    Long getQualityPostingId() {
        return qualityPostingId;
    }

    JudgedFact getFact() {
        return fact;
    }

    List<String> getAnswer() {
        return answer;
    }

    boolean sawClaude() {
        return sawClaude;
    }
}
