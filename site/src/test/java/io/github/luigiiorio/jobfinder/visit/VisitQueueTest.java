package io.github.luigiiorio.jobfinder.visit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.doAnswer;

class VisitQueueTest {

    private static final Visit VISIT = new Visit("10.0.0.1", "Mozilla/5.0", true, false, false, null, null, null);

    private final VisitService visits = mock(VisitService.class);
    private final VisitQueue queue = new VisitQueue(visits);

    @Test
    void anErrorStaysHere() throws Exception {
        doThrow(new IllegalStateException("The database is down")).when(visits).count(any(), any(Instant.class));
        assertThatCode(() -> queue.add(VISIT)).doesNotThrowAnyException();
        queue.finish();
        verify(visits, atLeastOnce()).count(any(), any(Instant.class));
    }

    @Test
    @Timeout(30)
    void whenTheDatabaseIsStuckNobodyWaits() throws Exception {
        CountDownLatch stuck = new CountDownLatch(1);
        doAnswer(call -> {
            stuck.await();
            return null;
        }).when(visits).count(any(), any(Instant.class));
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (int i = 0; i < 5000; i++) {
                queue.add(VISIT);
            }
        });
        stuck.countDown();
        queue.finish();
    }
}
