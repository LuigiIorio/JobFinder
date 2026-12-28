package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import io.github.luigiiorio.jobfinder.analysis.AutomaticReading;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

class HowItWorksControllerTest {

    @Test
    void theBetaLabelGoesAwayWhenTheAutomaticAnalysisIsOn() {
        assertThat(modelWith(false)).containsEntry("beta", true).containsEntry("syncTimes", "07:00 and 19:00");
        assertThat(modelWith(true)).containsEntry("beta", false);
    }

    private static ExtendedModelMap modelWith(boolean on) {
        AutomaticReading automaticReading = mock(AutomaticReading.class);
        when(automaticReading.isOn()).thenReturn(on);
        ExtendedModelMap model = new ExtendedModelMap();
        new HowItWorksController(List.of("07:00", "19:00"), automaticReading).howJobFinderWorks(model);
        return model;
    }
}
