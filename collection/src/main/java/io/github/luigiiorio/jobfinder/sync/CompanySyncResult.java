package io.github.luigiiorio.jobfinder.sync;

/**
 * Summary of one company in a sync.
 *
 * @param company    its name in the address of its job board
 * @param downloaded all the jobs on the job board, before leaving any out
 * @param saved      new jobs
 * @param updated    saved jobs that changed, or that are open again
 * @param closed     jobs no longer on the job board
 * @param skipped    left out: some data is missing, such as the place
 * @param filtered   left out: not a developer job
 * @param outside    left out: a developer job where an EU citizen needs a visa
 * @param error      why the sync of this company failed, null if it worked
 */
public record CompanySyncResult(String company, int downloaded, int saved, int updated, int closed, int skipped, int filtered,
                                int outside, String error) {

    static CompanySyncResult failed(String company, String error) {
        return new CompanySyncResult(company, 0, 0, 0, 0, 0, 0, 0, error);
    }
}
