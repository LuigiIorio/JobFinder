package io.github.luigiiorio.jobfinder.sync;

import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Checks every second instead of every hour, to see that the app starts the sync without anyone asking. */
@SpringBootTest(properties = {"jobfinder.sync.automatic=true", "jobfinder.sync.check-cron=* * * * * *"})
@Import(TestcontainersConfiguration.class)
class DailySyncTest {

    @MockitoBean
    SyncService syncService;

    @Test
    void syncStartsOnItsOwn() {
        // The check at startup can only count for one: the others come from the schedule
        verify(syncService, timeout(5000).atLeast(3)).syncDue();
    }
}
