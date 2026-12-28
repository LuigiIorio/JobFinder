package io.github.luigiiorio.jobfinder.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import io.github.luigiiorio.jobfinder.lock.DatabaseLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** The lock on a real PostgreSQL. Two PostingLock objects share only the database, like two copies of the app. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Timeout(20)
class PostingLockTest {

    @Autowired
    DatabaseLock databaseLock;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private final List<String> done = new CopyOnWriteArrayList<>();

    @Test
    void aSyncStartsBetweenTwoPostingsAndTheAnalysisGoesOnAfterIt() throws InterruptedException {
        PostingLock lock = new PostingLock(databaseLock);
        Thread sync = new Thread(() -> lock.run(() -> done.add("sync")));

        analyzeTwoPostings(lock, sync, () -> sync.getState() == Thread.State.WAITING);

        assertThat(done).containsExactly("posting 1", "sync", "posting 2");
    }

    @Test
    void theSyncOfAnotherCopyWaitsForItsTurnToo() throws InterruptedException {
        PostingLock otherCopy = new PostingLock(databaseLock);
        Thread sync = new Thread(() -> otherCopy.run(() -> done.add("sync")));

        analyzeTwoPostings(new PostingLock(databaseLock), sync, this::somebodyWaitsInTheDatabase);

        assertThat(done).containsExactly("posting 1", "sync", "posting 2");
    }

    @Test
    void onlyOnePaidRoundRunsInAllTheCopies() {
        Optional<Optional<String>> first = databaseLock.tryRun(DatabaseLock.Name.PAID_ROUND,
                () -> databaseLock.tryRun(DatabaseLock.Name.PAID_ROUND, () -> "second"));

        assertThat(first).contains(Optional.empty());
        assertThat(databaseLock.tryRun(DatabaseLock.Name.PAID_ROUND, () -> "third")).contains("third");
    }

    @Test
    void theLockIsFreeAgainWhenTheWorkFails() {
        assertThatThrownBy(() -> databaseLock.run(DatabaseLock.Name.POSTINGS, () -> {
            throw new IllegalStateException("broken");
        })).hasMessage("broken");

        assertThat(databaseLock.tryRun(DatabaseLock.Name.POSTINGS, () -> "free")).contains("free");
    }

    /** A copy that dies closes its connections: here PostgreSQL closes the one that has the lock. */
    @Test
    void theLockIsFreeAgainWhenTheCopyThatHasItDies() {
        String result = databaseLock.run(DatabaseLock.Name.POSTINGS, () -> {
            jdbcTemplate.queryForList("SELECT pg_terminate_backend(pid) FROM pg_locks WHERE locktype = 'advisory' AND objid = 1");
            waitUntil(() -> jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND objid = 1", Integer.class) == 0);
            return databaseLock.tryRun(DatabaseLock.Name.POSTINGS, () -> "another copy").orElseThrow();
        });

        assertThat(result).isEqualTo("another copy");
        assertThat(databaseLock.tryRun(DatabaseLock.Name.POSTINGS, () -> "free")).contains("free");
    }

    /** Claude is slow: the sync comes while the first posting is being read, and waits. */
    private void analyzeTwoPostings(PostingLock lock, Thread sync, BooleanSupplier syncIsWaiting) throws InterruptedException {
        CountDownLatch readingFirst = new CountDownLatch(1);
        Thread analysis = new Thread(() -> {
            lock.run(() -> {
                readingFirst.countDown();
                waitUntil(syncIsWaiting);
                return done.add("posting 1");
            });
            lock.run(() -> done.add("posting 2"));
        });
        analysis.start();
        readingFirst.await();
        sync.start();
        analysis.join();
        sync.join();
    }

    private boolean somebodyWaitsInTheDatabase() {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted", Integer.class) > 0;
    }

    private static void waitUntil(BooleanSupplier condition) {
        while (!condition.getAsBoolean()) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
