package io.github.luigiiorio.jobfinder.sync;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.function.Predicate;

import io.github.luigiiorio.jobfinder.company.AtsType;
import org.springframework.web.client.HttpClientErrorException;

/**
 * Downloads the postings of many companies: the job boards all together, and each of them only with the requests it accepts.
 * A job board that does not answer can take a minute for each company: after some failures in a row it is left alone.
 *
 * @param <T> what stands for a company
 */
final class BoardDownload<T> {

    /** After this many downloads failed in a row, a job board is down or has changed: its other companies wait for the next time. */
    static final int DOWN_AFTER = 5;
    /** "Too many requests": it is left in peace this long, then the same company is tried again. */
    private static final Duration REST = Duration.ofMinutes(1);

    /** What to do with the answer about a company. Several threads call it together, never two for the same company. */
    interface Receiver<T> {

        /** Asked before the download: which titles need the whole text (JobBoard). */
        Predicate<String> textNeeded(T company);

        void downloaded(T company, List<FetchedPosting> postings);

        void failed(T company, RuntimeException error);
    }

    private final Function<T, String> slug;
    private final Receiver<T> receiver;
    private final Duration rest;

    BoardDownload(Function<T, String> slug, Receiver<T> receiver) {
        this(slug, receiver, REST);
    }

    BoardDownload(Function<T, String> slug, Receiver<T> receiver, Duration rest) {
        this.rest = rest;
        this.slug = slug;
        this.receiver = receiver;
    }

    /** @return for each job board that is down, how many companies were not even tried */
    Map<AtsType, Integer> run(Map<JobBoard, List<T>> companies) {
        List<Queued> boards = companies.entrySet().stream().map(entry -> new Queued(entry.getKey(), entry.getValue())).toList();
        List<Future<?>> workers = new ArrayList<>();
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Queued board : boards) {
                for (int i = 0; i < board.jobBoard.requestsTogether(); i++) {
                    workers.add(threads.submit(board::work));
                }
            }
        }
        workers.forEach(BoardDownload::rethrowProblem);
        Map<AtsType, Integer> down = new EnumMap<>(AtsType.class);
        boards.stream().filter(Queued::isDown).forEach(board -> down.put(board.jobBoard.type(), board.waiting.size()));
        return down;
    }

    private static void rethrowProblem(Future<?> worker) {
        try {
            worker.get();
        } catch (ExecutionException e) {
            throw e.getCause() instanceof RuntimeException cause ? cause : new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** The companies of one job board. */
    private class Queued {

        private final JobBoard jobBoard;
        private final Queue<T> waiting;
        private int failedInARow;
        private long nextStart = System.nanoTime();

        Queued(JobBoard jobBoard, List<T> companies) {
            this.jobBoard = jobBoard;
            this.waiting = new ConcurrentLinkedQueue<>(companies);
        }

        void work() {
            while (!isDown()) {
                T company = waiting.poll();
                if (company == null) {
                    return;
                }
                waitForMyTurn();
                Predicate<String> textNeeded = receiver.textNeeded(company);
                List<FetchedPosting> postings;
                try {
                    postings = jobBoard.fetchPostings(slug.apply(company), textNeeded);
                } catch (HttpClientErrorException.TooManyRequests e) {
                    // Not a problem of this company
                    waiting.add(company);
                    tooManyRequests();
                    continue;
                } catch (RuntimeException e) {
                    // "This company is not here" is a good answer: the job board works
                    answered(e instanceof HttpClientErrorException.NotFound);
                    receiver.failed(company, e);
                    continue;
                }
                answered(true);
                receiver.downloaded(company, postings);
            }
        }

        private synchronized void answered(boolean well) {
            failedInARow = well ? 0 : failedInARow + 1;
        }

        private synchronized void tooManyRequests() {
            answered(false);
            nextStart = Math.max(nextStart, System.nanoTime() + rest.toNanos());
        }

        synchronized boolean isDown() {
            return failedInARow >= DOWN_AFTER;
        }

        private void waitForMyTurn() {
            Duration wait;
            synchronized (this) {
                long now = System.nanoTime();
                long start = Math.max(now, nextStart);
                nextStart = start + jobBoard.pause().toNanos();
                wait = Duration.ofNanos(start - now);
            }
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }
}
