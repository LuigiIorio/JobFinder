package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.Analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Analysis.WorkMode;
import io.swagger.v3.oas.annotations.media.Schema;

/** The facts of one posting, already checked. Null, or an empty list, means UNKNOWN. */
@Schema(description = "What the ad says. Null, or an empty list: the ad does not say it")
public record Facts(
        @Schema(example = "true") Boolean softwareDeveloper,
        @Schema(description = "ISO codes, or EU", example = "[\"DE\"]") List<String> countries,
        @Schema(example = "[\"Berlin\"]") List<String> cities,
        @Schema(description = "The minimum years of experience", example = "2") Integer minYears,
        @Schema(example = "MID") Seniority seniority,
        @Schema(example = "[\"English\"]") List<String> requiredLanguages,
        @Schema(description = "True: only for people who already live there", example = "null") Boolean residenceRequired,
        @Schema(example = "HYBRID") WorkMode workMode,
        @Schema(example = "PERMANENT") ContractType contractType,
        @Schema(example = "[\"Java\", \"Spring Boot\", \"PostgreSQL\"]") List<String> techStack,
        @Schema(description = "Where each fact comes from: the sentence of the ad, or the explanation of Claude", example = """
                {"PLACE": {"source": "STATED", "evidence": "Berlin, Germany"},
                 "MIN_YEARS": {"source": "STATED", "evidence": "2+ years of experience with Java"},
                 "SENIORITY": {"source": "INFERRED", "evidence": "Asks for 2 years and for autonomy on a service."}}""")
        Map<Fact, Origin> origins) {
}
