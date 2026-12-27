package io.github.luigiiorio.jobfinder.sync;

import java.util.List;

import io.github.luigiiorio.jobfinder.apidocs.ApiDocs;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Sync")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    /** The automatic sync is in DailySync. */
    @PostMapping("/sync")
    @Operation(summary = "Sync every company now", description = """
            Downloads the open jobs of every company, saves the new ones, updates the changed ones and closes the ones that \
            disappeared. It takes a minute or two, and answers with one summary per company. The app also does it on its own \
            every day.""")
    @SecurityRequirement(name = ApiDocs.PASSWORD)
    public List<CompanySyncResult> sync() {
        return syncService.syncAll();
    }
}
