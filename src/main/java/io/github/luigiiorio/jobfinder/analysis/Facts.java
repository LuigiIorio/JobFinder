package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.analysis.Analysis.ContractType;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Analysis.WorkMode;

/** The facts of one posting, already checked. Null, or an empty list, means UNKNOWN. */
public record Facts(Boolean softwareDeveloper, List<String> countries, List<String> cities, Integer minYears,
                    Seniority seniority, List<String> requiredLanguages, Boolean residenceRequired,
                    WorkMode workMode, ContractType contractType, List<String> techStack,
                    Map<Fact, Origin> origins) {
}
