package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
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
     * Analyzes a few waiting postings right now, and says how much it cost. It spends real money.
     *
     * @param dailyLimit  in place of the configured daily limit, for this round only. Refused online: there only the
     *                    settings decide, so not even the password can spend more than one day of limit
     * @param clearTitles read only the postings whose title is surely a developer job
     */
    @PostMapping("/analysis")
    public AnalysisSummary analyze(@RequestParam(defaultValue = "20") int limit,
                                   @RequestParam(required = false) Integer dailyLimit,
                                   @RequestParam(defaultValue = "false") boolean clearTitles) {
        if (dailyLimit != null && !dailyLimitCanBeRaised) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The daily limit changes only in the settings");
        }
        return analysisService.analyzeWaiting(limit, dailyLimit == null ? dailyLimitInTheSettings : dailyLimit, clearTitles);
    }

    /** Has the models read the postings of the quality check, and says how much each one cost. It spends real money. */
    @PostMapping("/analysis/comparison")
    public ModelComparison.Result compare(@RequestParam Set<ClaudeModel> models) {
        return modelComparison.compare(models);
    }

    /** The facts found so far, with where they come from. */
    @GetMapping("/analyses")
    public List<AnalyzedJob> analyses() {
        return analysisRepository.findAllToShow().stream().map(AnalyzedJob::of).toList();
    }
}
