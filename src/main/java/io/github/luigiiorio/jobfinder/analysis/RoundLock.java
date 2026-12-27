package io.github.luigiiorio.jobfinder.analysis;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/** Only one round spends money at a time, an analysis or a comparison: the second one does not start. */
@Component
class RoundLock {

    private final AtomicBoolean running = new AtomicBoolean();

    /** Empty if another round is running. */
    <T> Optional<T> tryRun(Supplier<T> round) {
        if (!running.compareAndSet(false, true)) {
            return Optional.empty();
        }
        try {
            return Optional.of(round.get());
        } finally {
            running.set(false);
        }
    }
}
