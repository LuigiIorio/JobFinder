package io.github.luigiiorio.jobfinder.posting;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import io.github.luigiiorio.jobfinder.lock.DatabaseLock;
import org.springframework.stereotype.Component;

/**
 * Sync and analysis never touch the postings at the same time, in any copy of the app: whoever comes second waits.
 * The sync takes the lock once for all the companies, the analysis once per posting. The lock is fair (first come,
 * first served), so a sync that has to start waits for one posting at most, and the analysis goes on after it.
 */
@Component
public class PostingLock {

    /** The queue inside this copy: only the first one waits in the database, so waiting never uses up the connections. */
    private final Lock thisCopy = new ReentrantLock(true);
    private final DatabaseLock allCopies;

    public PostingLock(DatabaseLock allCopies) {
        this.allCopies = allCopies;
    }

    public <T> T run(Supplier<T> work) {
        thisCopy.lock();
        try {
            return allCopies.run(DatabaseLock.Name.POSTINGS, work);
        } finally {
            thisCopy.unlock();
        }
    }
}
