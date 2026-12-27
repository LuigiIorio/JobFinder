package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Set;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AnalysisController {

    private final AnalysisService analysisService;
    private final ModelComparison modelComparison;
    private final AnalysisRepository analysisRepository;

    public AnalysisController(AnalysisService analysisService, ModelComparison modelComparison,
                              AnalysisRepository analysisRepository) {
        this.analysisService = analysisService;
        this.modelComparison = modelComparison;
        this.analysisRepository = analysisRepository;
    }

    /**
     * Analyzes a few waiting postings right now, and says how much it cost. It spends real money.
     *
     * @param dailyLimit  in place of the configured daily limit, for this round only
     * @param clearTitles read only the postings whose title is surely a developer job
     */
    @PostMapping("/analysis")
    public AnalysisSummary analyze(@RequestParam(defaultValue = "20") int limit,
                                   @RequestParam(defaultValue = "${jobfinder.analysis.daily-limit}") int dailyLimit,
                                   @RequestParam(defaultValue = "false") boolean clearTitles) {
        return analysisService.analyzeWaiting(limit, dailyLimit, clearTitles);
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
