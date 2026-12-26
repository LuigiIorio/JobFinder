package io.github.luigiiorio.jobfinder.sync;

/**
 * Summary of one company in a sync. skipped: missing data. filtered: not a developer role.
 * error is null when the sync of the company worked.
 */
public record CompanySyncResult(String company, int saved, int updated, int closed, int skipped, int filtered,
                                String error) {

    static CompanySyncResult failed(String company, String error) {
        return new CompanySyncResult(company, 0, 0, 0, 0, 0, error);
    }
}
