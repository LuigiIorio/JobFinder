package io.github.luigiiorio.jobfinder.sync;

/** Summary of one company in a sync. error is null when the fetch worked. */
public record CompanySyncResult(String company, int saved, int updated, int closed, int skipped, String error) {

    static CompanySyncResult failed(String company, String error) {
        return new CompanySyncResult(company, 0, 0, 0, 0, error);
    }
}
