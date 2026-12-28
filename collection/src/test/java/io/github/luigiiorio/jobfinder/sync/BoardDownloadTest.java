package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/** Many companies, few requests: with job boards that are not real. */
class BoardDownloadTest {

    private static final Duration REST = Duration.ofMillis(100);

    private final ConcurrentLinkedQueue<String> downloaded = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<String> failed = new ConcurrentLinkedQueue<>();

    @Test
    void everyCompanyIsAskedOnceAndNeverMoreThanTwoTogether() {
        AtomicInteger now = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();

        Map<AtsType, Integer> down = run(new Board(AtsType.ASHBY, 2, Duration.ZERO, company -> {
            most.accumulateAndGet(now.incrementAndGet(), Math::max);
            sleep(5);
            now.decrementAndGet();
            return List.of();
        }), companies(30));

        assertThat(down).isEmpty();
        assertThat(downloaded).containsExactlyInAnyOrderElementsOf(companies(30));
        assertThat(most.get()).isEqualTo(2);
    }

    @Test
    void betweenTwoRequestsItWaits() {
        long start = System.nanoTime();

        run(new Board(AtsType.LEVER, 1, Duration.ofMillis(50), company -> List.of()), companies(5));

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(200));
    }

    /** "Not found" is about the company. */
    @Test
    void companiesThatAreNotThereDoNotStopTheOthers() {
        Map<AtsType, Integer> down = run(new Board(AtsType.LEVER, 1, Duration.ZERO, company -> {
            throw error(HttpStatus.NOT_FOUND);
        }), companies(10));

        assertThat(down).isEmpty();
        assertThat(failed).hasSize(10);
    }

    @Test
    void aJobBoardThatIsDownIsLeftAlone() {
        Map<AtsType, Integer> down = run(new Board(AtsType.LEVER, 1, Duration.ZERO, company -> {
            throw new RestClientException("down");
        }), companies(20));

        assertThat(down).containsEntry(AtsType.LEVER, 15);
        assertThat(failed).hasSize(5);
    }

    /** It asks to slow down: after a rest the same company is tried again, and it is not a failure of the company. */
    @Test
    void tooManyRequestsMeansWaitAndTryAgain() {
        AtomicInteger asked = new AtomicInteger();

        Map<AtsType, Integer> down = run(new Board(AtsType.GREENHOUSE, 1, Duration.ZERO, company -> {
            if (asked.incrementAndGet() == 2) {
                throw error(HttpStatus.TOO_MANY_REQUESTS);
            }
            return List.of();
        }), companies(4));

        assertThat(down).isEmpty();
        assertThat(failed).isEmpty();
        assertThat(downloaded).containsExactlyInAnyOrderElementsOf(companies(4));
        assertThat(asked.get()).isEqualTo(5);
    }

    @Test
    void aJobBoardThatKeepsRefusingIsLeftAloneToo() {
        Map<AtsType, Integer> down = run(new Board(AtsType.GREENHOUSE, 1, Duration.ZERO, company -> {
            throw error(HttpStatus.TOO_MANY_REQUESTS);
        }), companies(8));

        assertThat(down).containsEntry(AtsType.GREENHOUSE, 8);
        assertThat(failed).isEmpty();
    }

    /** For example the database is not there: the sync must not end as if all was well. */
    @Test
    void aProblemOfOursIsNotHidden() {
        BoardDownload<String> download = new BoardDownload<>(Function.identity(), new BoardDownload.Receiver<>() {

            @Override
            public Predicate<String> textNeeded(String company) {
                return title -> true;
            }

            @Override
            public void downloaded(String company, List<FetchedPosting> postings) {
                throw new IllegalStateException("no database");
            }

            @Override
            public void failed(String company, RuntimeException error) {
            }
        }, REST);

        assertThatThrownBy(() -> download.run(Map.of(new Board(AtsType.LEVER, 1, Duration.ZERO, company -> List.of()), companies(3))))
                .hasMessage("no database");
    }

    private Map<AtsType, Integer> run(JobBoard jobBoard, List<String> companies) {
        return new BoardDownload<>(Function.identity(), new BoardDownload.Receiver<String>() {

            @Override
            public Predicate<String> textNeeded(String company) {
                return title -> true;
            }

            @Override
            public void downloaded(String company, List<FetchedPosting> postings) {
                downloaded.add(company);
            }

            @Override
            public void failed(String company, RuntimeException error) {
                failed.add(company);
            }
        }, REST).run(Map.of(jobBoard, companies));
    }

    private static List<String> companies(int count) {
        return IntStream.range(0, count).mapToObj(i -> "company" + i).toList();
    }

    private static HttpClientErrorException error(HttpStatus status) {
        return HttpClientErrorException.create(status, status.getReasonPhrase(), new HttpHeaders(), new byte[0], StandardCharsets.UTF_8);
    }

    private static void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Board(AtsType type, int requestsTogether, Duration pause, Function<String, List<FetchedPosting>> answer) implements JobBoard {

        @Override
        public List<FetchedPosting> fetchPostings(String board, Predicate<String> textNeeded) {
            return answer.apply(board);
        }
    }
}
