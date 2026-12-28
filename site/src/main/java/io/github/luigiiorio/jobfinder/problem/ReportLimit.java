package io.github.luigiiorio.jobfinder.problem;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** How many reports one computer can send in an hour. The addresses stay only in memory: they are never saved or written in the log. */
class ReportLimit {

    private static final Duration AN_HOUR = Duration.ofHours(1);

    private final int perHour;
    private final Map<String, Deque<Instant>> sent = new HashMap<>();

    ReportLimit(int perHour) {
        this.perHour = perHour;
    }

    /** Also counts it. */
    synchronized boolean allows(String address, Instant now) {
        forgetOlderThanAnHour(now);
        Deque<Instant> times = sent.computeIfAbsent(address, unused -> new ArrayDeque<>());
        if (times.size() >= perHour) {
            return false;
        }
        times.add(now);
        return true;
    }

    /** Also when nobody sends anything: the privacy page says that an address is kept for about an hour. */
    synchronized void forgetOlderThanAnHour(Instant now) {
        sent.values().forEach(times -> times.removeIf(time -> !time.isAfter(now.minus(AN_HOUR))));
        sent.values().removeIf(Deque::isEmpty);
    }

    synchronized int addresses() {
        return sent.size();
    }
}
