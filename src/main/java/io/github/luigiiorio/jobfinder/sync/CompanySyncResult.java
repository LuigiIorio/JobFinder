package io.github.luigiiorio.jobfinder.sync;

import io.swagger.v3.oas.annotations.media.Schema;

/** Summary of one company in a sync. */
public record CompanySyncResult(
        @Schema(description = "The name of the company in the address of its job board", example = "acme") String company,
        @Schema(description = "All the jobs on the job board, before leaving any out", example = "120") int downloaded,
        @Schema(description = "New jobs", example = "2") int saved,
        @Schema(description = "Saved jobs that changed, or that are open again", example = "1") int updated,
        @Schema(description = "Jobs no longer on the job board", example = "1") int closed,
        @Schema(description = "Left out: some data is missing, such as the place", example = "0") int skipped,
        @Schema(description = "Left out: not a developer job", example = "37") int filtered,
        @Schema(description = "Left out: a developer job where an EU citizen needs a visa", example = "5") int outside,
        @Schema(description = "Why the sync of this company failed. Null if it worked", types = {"string", "null"}, example = "null")
        String error) {

    static CompanySyncResult failed(String company, String error) {
        return new CompanySyncResult(company, 0, 0, 0, 0, 0, 0, 0, error);
    }
}
