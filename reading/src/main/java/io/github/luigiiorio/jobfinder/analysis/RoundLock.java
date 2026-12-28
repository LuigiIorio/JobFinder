package io.github.luigiiorio.jobfinder.analysis;

import java.util.Optional;
import java.util.function.Supplier;

import io.github.luigiiorio.jobfinder.lock.DatabaseLock;
import org.springframework.stereotype.Component;

/**
 * Only one round spends money at a time, an analysis or a comparison, in any copy of the app: the second one does not start.
 * This is also why the daily limit can be counted without surprises.
 */
@Component
class RoundLock {

    private final DatabaseLock lock;

    RoundLock(DatabaseLock lock) {
        this.lock = lock;
    }

    /** Empty if another round is running. */
    <T> Optional<T> tryRun(Supplier<T> round) {
        return lock.tryRun(DatabaseLock.Name.PAID_ROUND, round);
    }
}
