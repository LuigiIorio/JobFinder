package io.github.luigiiorio.jobfinder.visit;

/**
 * Something a visitor did, as it waits in memory to be counted.
 *
 * @param address of the computer, only to make the code of the visitor: it is never saved or written in the log
 * @param adOpened with a page if the ad has a page of its own, without one if it opens next to the list
 * @param search  null if no filter was changed
 * @param site    where the visitor comes from, null if it is not known
 * @param country two letters, null if it is not known
 */
record Visit(String address, String browser, boolean page, boolean adOpened, boolean apply, Search search, String site,
             String country) {

    /** So that a log line can never show the address by mistake. */
    @Override
    public String toString() {
        return "Visit";
    }
}
