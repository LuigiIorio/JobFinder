package io.github.luigiiorio.jobfinder.analysis;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Where a fact comes from. evidence: the sentence copied from the ad (STATED) or Claude's explanation (INFERRED). */
@Embeddable
public record Origin(@Enumerated(EnumType.STRING) Source source, String evidence) {

    public enum Source {
        STATED, INFERRED
    }
}
