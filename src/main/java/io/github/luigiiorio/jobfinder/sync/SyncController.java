package io.github.luigiiorio.jobfinder.sync;

import java.util.List;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    /** Syncs every company right now. The automatic sync is in DailySync. */
    @PostMapping("/sync")
    public List<CompanySyncResult> sync() {
        return syncService.syncAll();
    }
}
