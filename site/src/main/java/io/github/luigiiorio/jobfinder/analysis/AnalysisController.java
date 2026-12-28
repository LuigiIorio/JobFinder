package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import io.github.luigiiorio.jobfinder.apidocs.ApiDocs;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Analysis")
public class AnalysisController {

    private final AnalysisRepository analysisRepository;

    public AnalysisController(AnalysisRepository analysisRepository) {
        this.analysisRepository = analysisRepository;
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
