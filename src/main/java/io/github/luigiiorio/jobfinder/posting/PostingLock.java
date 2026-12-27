package io.github.luigiiorio.jobfinder.posting;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/**
 * Sync and analysis never touch the postings at the same time: whoever comes second waits.
 * The sync takes the lock once for all the companies, the analysis once per posting. The lock is fair (first come,
 * first served), so a sync that has to start waits for one posting at most, and the analysis goes on after it.
 */
@Component
public class PostingLock {

    private final Lock lock = new ReentrantLock(true);

    public <T> T run(Supplier<T> work) {
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }
}
