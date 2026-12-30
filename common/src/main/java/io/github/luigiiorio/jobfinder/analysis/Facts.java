package io.github.luigiiorio.jobfinder.analysis;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The facts of one posting, already checked. Null, or an empty list, means UNKNOWN: the ad does not say it, or it is not clear and the
 * fact is in "unclear".
 */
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
        @Schema(description = "The ones the candidate must know, not the ones that are only a plus",
                example = "[{\"name\": \"Java\", \"minYears\": 2, \"oneIsEnough\": false}]")
        List<ProgrammingLanguage> programmingLanguages,
        @Schema(description = "Where each fact comes from: the sentence of the ad, or the explanation of Claude", example = """
                {"PLACE": {"source": "STATED", "evidence": "Berlin, Germany"},
                 "MIN_YEARS": {"source": "STATED", "evidence": "2+ years of experience with Java"},
                 "SENIORITY": {"source": "INFERRED", "evidence": "Asks for 2 years and for autonomy on a service."}}""")
        Map<Fact, Origin> origins,
        @Schema(description = "The other possible level, next to the first one. Null if the level is clear", example = "SENIOR") Seniority otherSeniority,
        @Schema(description = "Where the ad contradicts itself, with what it says on each side. Only work mode, languages and residence", example = "{}")
        Map<Fact, List<Side>> unclear) {

    /** The older facts do not have the programming languages (until 28 December 2026) and what is not clear (until 30 December 2026). */
    public Facts {
        programmingLanguages = programmingLanguages == null ? List.of() : programmingLanguages;
        unclear = unclear == null ? Map.of() : unclear;
    }

    /** With one level, and nothing that is not clear. */
    public Facts(Boolean softwareDeveloper, List<String> countries, List<String> cities, Integer minYears, Seniority seniority,
                 List<String> requiredLanguages, Boolean residenceRequired, WorkMode workMode, ContractType contractType,
                 List<String> techStack, List<ProgrammingLanguage> programmingLanguages, Map<Fact, Origin> origins) {
        this(softwareDeveloper, countries, cities, minYears, seniority, requiredLanguages, residenceRequired, workMode, contractType,
                techStack, programmingLanguages, origins, null, Map.of());
    }

    /** Without the programming languages. */
    public Facts(Boolean softwareDeveloper, List<String> countries, List<String> cities, Integer minYears, Seniority seniority,
                 List<String> requiredLanguages, Boolean residenceRequired, WorkMode workMode, ContractType contractType,
                 List<String> techStack, Map<Fact, Origin> origins) {
        this(softwareDeveloper, countries, cities, minYears, seniority, requiredLanguages, residenceRequired, workMode, contractType,
                techStack, List.of(), origins);
    }

    public Facts withPlace(List<String> countries, List<String> cities) {
        return new Facts(softwareDeveloper, List.copyOf(countries), List.copyOf(cities), minYears, seniority, requiredLanguages, residenceRequired,
                workMode, contractType, techStack, programmingLanguages, origins, otherSeniority, unclear);
    }

    public Facts withRequiredLanguages(List<String> requiredLanguages) {
        return new Facts(softwareDeveloper, countries, cities, minYears, seniority, List.copyOf(requiredLanguages), residenceRequired, workMode,
                contractType, techStack, programmingLanguages, origins, otherSeniority, unclear);
    }

    /** With the reason of the new languages, because the sentence of the ad does not name them all. */
    public Facts withRequiredLanguages(List<String> requiredLanguages, Origin origin) {
        Map<Fact, Origin> others = new EnumMap<>(Fact.class);
        others.putAll(origins);
        others.put(Fact.LANGUAGES, origin);
        return new Facts(softwareDeveloper, countries, cities, minYears, seniority, List.copyOf(requiredLanguages), residenceRequired, workMode,
                contractType, techStack, programmingLanguages, others, otherSeniority, unclear);
    }

    /** As if the ad did not say if one must already live there. */
    public Facts withoutResidence() {
        Map<Fact, Origin> others = new EnumMap<>(Fact.class);
        origins.forEach((fact, origin) -> {
            if (fact != Fact.RESIDENCE) {
                others.put(fact, origin);
            }
        });
        return new Facts(softwareDeveloper, countries, cities, minYears, seniority, requiredLanguages, null, workMode, contractType,
                techStack, programmingLanguages, others, otherSeniority, unclear);
    }

    public Facts withDoubts(Seniority otherSeniority, Map<Fact, List<Side>> unclear) {
        return new Facts(softwareDeveloper, countries, cities, minYears, seniority, requiredLanguages, residenceRequired, workMode, contractType,
                techStack, programmingLanguages, origins, otherSeniority, unclear);
    }
}
