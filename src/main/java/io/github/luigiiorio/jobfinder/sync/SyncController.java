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

    /** Started by hand while we develop: the daily scheduler comes later (see docs/06-roadmap.md). */
    @PostMapping("/sync")
    public List<CompanySyncResult> sync() {
        return syncService.syncAll();
    }
}
