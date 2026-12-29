package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;

/** The least time between the start of two requests to a job board, all its companies together. */
final class Turns {

    private final long pause;
    private long nextStart = System.nanoTime();

    Turns(Duration pause) {
        this.pause = pause.toNanos();
    }

    void waitForMine() {
        long wait;
        synchronized (this) {
            long now = System.nanoTime();
            long start = Math.max(now, nextStart);
            nextStart = start + pause;
            wait = start - now;
        }
        try {
            Thread.sleep(Duration.ofNanos(wait));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
