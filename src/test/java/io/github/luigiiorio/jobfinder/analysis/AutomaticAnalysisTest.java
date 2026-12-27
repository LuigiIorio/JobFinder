package io.github.luigiiorio.jobfinder.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.sync.CompanySyncResult;
import io.github.luigiiorio.jobfinder.sync.GreenhouseClient;
import io.github.luigiiorio.jobfinder.sync.LeverClient;
import io.github.luigiiorio.jobfinder.sync.SyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The analysis starts on its own after a sync, and the sync does not care how it goes. */
@SpringBootTest(properties = "jobfinder.analysis.automatic=true")
@Import(TestcontainersConfiguration.class)
class AutomaticAnalysisTest {

    @Autowired
    SyncService syncService;

    @MockitoBean
    AnalysisService analysisService;

    @MockitoBean
    GreenhouseClient greenhouseClient; // every board is empty

    @MockitoBean
    LeverClient leverClient; // same here

    @Test
    void everySyncStartsAnAnalysis() {
        when(analysisService.analyzeWaiting(anyInt())).thenThrow(new IllegalStateException("broken"));

        assertThat(syncService.syncAll()).extracting(CompanySyncResult::error).containsOnlyNulls();

        verify(analysisService, timeout(5000)).analyzeWaiting(Integer.MAX_VALUE);
    }
}
