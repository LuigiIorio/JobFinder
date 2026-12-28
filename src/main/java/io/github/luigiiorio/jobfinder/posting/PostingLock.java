package io.github.luigiiorio.jobfinder.posting;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import io.github.luigiiorio.jobfinder.lock.DatabaseLock;
import org.springframework.stereotype.Component;

/**
 * One sync at a time, in any copy of the app: whoever comes second waits, first come, first served.
 * The analysis does not need it: it works on its own list (Reading).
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
