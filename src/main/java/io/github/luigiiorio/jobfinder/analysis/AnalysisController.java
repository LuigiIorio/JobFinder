package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Set;

import io.github.luigiiorio.jobfinder.apidocs.ApiDocs;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Tag(name = "Analysis")
public class AnalysisController {

    private final AnalysisService analysisService;
    private final ModelComparison modelComparison;
    private final AnalysisRepository analysisRepository;
    private final int dailyLimitInTheSettings;
    private final boolean dailyLimitCanBeRaised;

    public AnalysisController(AnalysisService analysisService, ModelComparison modelComparison,
                              AnalysisRepository analysisRepository,
                              @Value("${jobfinder.analysis.daily-limit}") int dailyLimitInTheSettings,
                              @Value("${jobfinder.analysis.daily-limit-can-be-raised}") boolean dailyLimitCanBeRaised) {
        this.analysisService = analysisService;
        this.modelComparison = modelComparison;
        this.analysisRepository = analysisRepository;
        this.dailyLimitInTheSettings = dailyLimitInTheSettings;
        this.dailyLimitCanBeRaised = dailyLimitCanBeRaised;
    }

    /**
     * @param dailyLimit refused online: there only the settings decide, so not even the password can spend more than
     *                   one day of limit
     */
    @PostMapping("/analysis")
    @Operation(summary = "Read the newest waiting ads now", description = """
            Claude reads the newest ads that are still waiting, saves their facts, and the answer says how much it cost. \
            It spends real money, up to the daily limit.""")
    @SecurityRequirement(name = ApiDocs.PASSWORD)
    public AnalysisSummary analyze(
            @Parameter(description = "How many ads to read at most") @RequestParam(defaultValue = "20") int limit,
            @Parameter(description = "Another daily limit, for this round only. Refused on the live site (400)")
            @RequestParam(required = false) Integer dailyLimit,
            @Parameter(description = "Read only the ads whose title is surely a developer job")
            @RequestParam(defaultValue = "false") boolean clearTitles) {
        if (dailyLimit != null && !dailyLimitCanBeRaised) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The daily limit changes only in the settings");
        }
        return analysisService.analyzeWaiting(limit, dailyLimit == null ? dailyLimitInTheSettings : dailyLimit, clearTitles);
    }

    @PostMapping("/analysis/comparison")
    @Operation(summary = "Compare the Claude models", description = """
            Each chosen model reads the same sample of ads, to see which one to use and how much it costs. The jobs on the \
            site do not change. It spends real money, up to the daily limit, but what was already read is not paid again.""")
    @SecurityRequirement(name = ApiDocs.PASSWORD)
    public ModelComparison.Result compare(
            @Parameter(description = "The models to compare") @RequestParam Set<ClaudeModel> models) {
        return modelComparison.compare(models);
    }

    @GetMapping("/analyses")
    @Operation(summary = "List the facts extracted from the ads", description = """
            The open jobs that Claude has read, the last one read first. Each fact comes with its origin: the sentence \
            copied from the ad, or the explanation of Claude.""")
    @SecurityRequirement(name = ApiDocs.PASSWORD)
    public List<AnalyzedJob> analyses() {
        return analysisRepository.findAllToShow().stream().map(AnalyzedJob::of).toList();
    }
}
