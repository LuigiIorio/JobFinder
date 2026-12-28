package io.github.luigiiorio.jobfinder.analysis;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Where a fact comes from. */
@Embeddable
public record Origin(
        @Schema(description = "STATED: the ad says it. INFERRED: Claude understood it from the ad", example = "STATED")
        @Enumerated(EnumType.STRING) Source source,
        @Schema(description = "The sentence copied from the ad (STATED) or the explanation of Claude (INFERRED)",
                example = "2+ years of experience with Java")
        String evidence) {

    public enum Source {
        STATED, INFERRED
    }
}
