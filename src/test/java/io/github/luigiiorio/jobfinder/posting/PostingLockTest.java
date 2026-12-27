package io.github.luigiiorio.jobfinder.posting;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class PostingLockTest {

    private final PostingLock lock = new PostingLock();
    private final List<String> done = new CopyOnWriteArrayList<>();

    @Test
    @Timeout(10)
    void aSyncStartsBetweenTwoPostingsAndTheAnalysisGoesOnAfterIt() throws InterruptedException {
        CountDownLatch readingFirst = new CountDownLatch(1);
        Thread sync = new Thread(() -> lock.run(() -> done.add("sync")));
        Thread analysis = new Thread(() -> {
            lock.run(() -> {
                readingFirst.countDown();
                // Claude is slow: the sync comes in the meantime and waits
                while (sync.getState() != Thread.State.WAITING) {
                    Thread.onSpinWait();
                }
                return done.add("posting 1");
            });
            lock.run(() -> done.add("posting 2"));
        });

        analysis.start();
        readingFirst.await();
        sync.start();
        analysis.join();
        sync.join();

        assertThat(done).containsExactly("posting 1", "sync", "posting 2");
    }
}
