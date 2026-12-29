package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import io.github.luigiiorio.jobfinder.posting.Outbox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** One start of the service: it syncs what is due, then sends. */
@ExtendWith(OutputCaptureExtension.class)
class CollectionTest {

    private final SyncService syncService = mock(SyncService.class);
    private final Outbox outbox = mock(Outbox.class);

    /** Also when no company is due: a message of the last time can still be here. The slow job boards do not make the others wait. */
    @Test
    void firstItSyncsThenItSends(CapturedOutput output) {
        when(syncService.syncDue(any())).thenReturn(List.of());

        new Collection(syncService, outbox, false).run(null);

        var order = inOrder(syncService, outbox);
        order.verify(syncService).syncDue(argThat(boards -> boards.test(new AshbyClient()) && !boards.test(new TeamtailorClient())));
        order.verify(outbox).sendChanged();
        order.verify(syncService).syncDue(argThat(boards -> !boards.test(new AshbyClient()) && boards.test(new TeamtailorClient())));
        order.verify(outbox).sendChanged();
        assertThat(output).contains("Collection finished: 0 companies synced"); // the alarm counts it
    }

    @Test
    void byHandItCanSyncEverything() {
        new Collection(syncService, outbox, true).run(null);

        verify(syncService, times(2)).syncAll(any());
        verify(syncService, never()).syncDue(any());
    }

    @Test
    void saysHowMuchMemoryItNeeded(@TempDir Path folder, CapturedOutput output) throws IOException {
        Path status = Files.writeString(folder.resolve("status"), "Name:\tjava\nVmHWM:\t  381952 kB\nVmRSS:\t  300000 kB\n");

        Collection.logMemory(status);
        Collection.logMemory(folder.resolve("nothing"));

        assertThat(output).containsOnlyOnce("Memory: 373 MB at most");
    }
}
