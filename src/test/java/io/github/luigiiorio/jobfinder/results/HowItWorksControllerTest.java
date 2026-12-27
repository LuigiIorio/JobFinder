package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

class HowItWorksControllerTest {

    @Test
    void theBetaLabelGoesAwayWhenTheAutomaticAnalysisIsOn() {
        assertThat(modelWith(false)).containsEntry("beta", true).containsEntry("syncTimes", "07:00 and 19:00");
        assertThat(modelWith(true)).containsEntry("beta", false);
    }

    private static ExtendedModelMap modelWith(boolean automaticAnalysis) {
        ExtendedModelMap model = new ExtendedModelMap();
        new HowItWorksController(List.of("07:00", "19:00"), automaticAnalysis).howJobFinderWorks(model);
        return model;
    }
}
