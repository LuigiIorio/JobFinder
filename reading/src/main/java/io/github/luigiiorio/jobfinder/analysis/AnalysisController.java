package io.github.luigiiorio.jobfinder.analysis;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AnalysisController {

    private final AnalysisService analysisService;
    private final ModelComparison modelComparison;
    private final int dailyLimitInTheSettings;
    private final boolean dailyLimitCanBeRaised;

    public AnalysisController(AnalysisService analysisService, ModelComparison modelComparison,
                              @Value("${jobfinder.analysis.daily-limit}") int dailyLimitInTheSettings,
                              @Value("${jobfinder.analysis.daily-limit-can-be-raised}") boolean dailyLimitCanBeRaised) {
        this.analysisService = analysisService;
        this.modelComparison = modelComparison;
        this.dailyLimitInTheSettings = dailyLimitInTheSettings;
        this.dailyLimitCanBeRaised = dailyLimitCanBeRaised;
    }

    /**
     * Claude reads the newest ads that are still waiting, and the answer says how much it cost. It spends real money.
     *
     * @param limit       how many ads to read at most
     * @param clearTitles read only the ads whose title is surely a developer job
     * @param dailyLimit  another limit for this round only. Refused online: there only the settings decide, so not even the
     *                    password can spend more than one day of limit
     */
    @PostMapping("/analysis")
    public AnalysisSummary analyze(@RequestParam(defaultValue = "20") int limit, @RequestParam(required = false) Integer dailyLimit,
                                   @RequestParam(defaultValue = "false") boolean clearTitles) {
        if (dailyLimit != null && !dailyLimitCanBeRaised) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The daily limit changes only in the settings");
        }
        return analysisService.analyzeWaiting(limit, dailyLimit == null ? dailyLimitInTheSettings : dailyLimit, clearTitles);
    }

    /**
     * Each chosen model reads the same sample of ads, to see which one to use and how much it costs. The jobs on the site do not
     * change. It spends real money, up to the daily limit, but what was already read is not paid again.
     */
    @PostMapping("/analysis/comparison")
    public ModelComparison.Result compare(@RequestParam Set<ClaudeModel> models) {
        return modelComparison.compare(models);
    }
}
