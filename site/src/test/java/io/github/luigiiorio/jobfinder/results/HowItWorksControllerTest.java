package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

class HowItWorksControllerTest {

    @Test
    void theTimesFollowTheSetting() {
        ExtendedModelMap model = new ExtendedModelMap();
        new HowItWorksController(List.of("07:00", "19:00")).howJobFinderWorks(model);

        assertThat(model).containsEntry("syncTimes", "07:00 and 19:00");
    }
}
