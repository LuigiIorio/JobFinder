package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AnalysisController {

    private final AnalysisService analysisService;
    private final AnalysisRepository analysisRepository;

    public AnalysisController(AnalysisService analysisService, AnalysisRepository analysisRepository) {
        this.analysisService = analysisService;
        this.analysisRepository = analysisRepository;
    }

    /** Analyzes a few waiting postings right now, and says how much it cost. It spends real money. */
    @PostMapping("/analysis")
    public AnalysisSummary analyze(@RequestParam(defaultValue = "20") int limit) {
        return analysisService.analyzeWaiting(limit);
    }

    /** The facts found so far, with where they come from. */
    @GetMapping("/analyses")
    public List<AnalyzedJob> analyses() {
        return analysisRepository.findAllToShow().stream().map(AnalyzedJob::of).toList();
    }
}
