package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;

import io.github.luigiiorio.jobfinder.company.AtsType;

/**
 * A system where companies publish their jobs. To add one:
 * <ul>
 * <li>a class that implements this, and its name in AtsType. The sync finds the class on its own. If the answer of the job board is
 * one list in JSON, JobReader does the rest: see GreenhouseClient
 * <li>its companies, in a migration
 * <li>its line in FindCompanies, for the weekly search of new companies: a test fails until it is there
 * <li>a fake one in SyncServiceTest: without it the test asks the real job board
 * <li>the address of its job pages in OriginalAd, in the site. Nothing fails without it, but "Apply" does not check if the job is still there
 * </ul>
 */
public interface JobBoard {

    AtsType type();

    /**
     * Downloads all open postings of one company. Throws an exception if they cannot be read: an empty list means that there are
     * none, and the second time in a row it closes the ones we have.
     *
     * @param board      the name of the company in the address of its job board
     * @param textNeeded from the title of a job: false if its description is not needed, and then it is null. With thousands of jobs it
     *                   is a lot of memory
     */
    List<FetchedPosting> fetchPostings(String board, Predicate<String> textNeeded);

    /** How many requests it can get at the same time. With 8 Greenhouse blocked us, with 2 it did not (28 December 2026). */
    default int requestsTogether() {
        return 2;
    }

    /**
     * The least time between the start of a request and the start of the next one. After about 500 requests in one minute
     * Greenhouse blocked us (28 December 2026): this makes 240 at most.
     */
    default Duration pause() {
        return Duration.ofMillis(250);
    }
}
