package io.github.luigiiorio.jobfinder.problem;

import java.time.Duration;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saves what the visitors report, with two limits against spam: for each computer in an hour, and for everybody in a day. */
@Service
public class ProblemReportService {

    private static final Logger log = LoggerFactory.getLogger(ProblemReportService.class);

    private static final Duration SAME_REPORT = Duration.ofMinutes(10);

    private final ProblemReportRepository reports;
    private final ReportLimit limit;
    private final int perDay;
    private final int monthsKept;

    ProblemReportService(ProblemReportRepository reports, @Value("${jobfinder.problem.per-hour}") int perHour,
                         @Value("${jobfinder.problem.per-day}") int perDay, @Value("${jobfinder.problem.months-kept}") int monthsKept) {
        this.reports = reports;
        this.limit = new ReportLimit(perHour);
        this.perDay = perDay;
        this.monthsKept = monthsKept;
    }

    /**
     * The same report again in a few minutes is a second click on "Send": it is already saved, and it does not count for the limits.
     *
     * @param address of the computer that sends it, only for the limit
     * @return false if there are too many: nothing is saved
     */
    @Transactional
    boolean save(String message, String email, String page, String address, Instant now) {
        reports.oneAtATime();
        if (reports.isThere(message, email, page, now.minus(SAME_REPORT))) {
            return true;
        }
        if (reports.countByReportedAtAfter(now.minus(Duration.ofDays(1))) >= perDay || !limit.allows(address, now)) {
            log.warn("A problem report was refused: too many");
            return false;
        }
        reports.save(new ProblemReport(message, email, page, now));
        // Without the text and the email: they are personal, and the log is not the place for them
        log.info("New problem report about {}", page);
        return true;
    }

    @Transactional(readOnly = true)
    List<ProblemReport> newestFirst() {
        return reports.findAllByOrderByReportedAtDesc();
    }

    @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    void forgetOldAddresses() {
        limit.forgetOlderThanAnHour(Instant.now());
    }

    /** Every night, with the forgotten accounts. */
    @Scheduled(cron = "${jobfinder.account.cleanup-cron}", zone = "${jobfinder.sync.zone}")
    @Transactional
    public void deleteOldReports() {
        deleteOldReports(Instant.now());
    }

    @Transactional
    public int deleteOldReports(Instant now) {
        return reports.deleteReportedBefore(now.atZone(ZoneOffset.UTC).minus(Period.ofMonths(monthsKept)).toInstant());
    }

    public int getMonthsKept() {
        return monthsKept;
    }
}
