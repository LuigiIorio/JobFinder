package io.github.luigiiorio.jobfinder.analysis;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * How many postings Claude can read in one day, so a mistake can never spend more than that.
 * The day starts at midnight in the time zone of the syncs. Only one round runs at a time, so nobody else is counting.
 */
@Component
public class DailyLimit {

    private final AnalysisDayRepository analysisDayRepository;
    private final int limit;
    private final ZoneId zone;

    public DailyLimit(AnalysisDayRepository analysisDayRepository,
                      @Value("${jobfinder.analysis.daily-limit}") int limit,
                      @Value("${jobfinder.sync.zone}") String zone) {
        this.analysisDayRepository = analysisDayRepository;
        this.limit = limit;
        this.zone = ZoneId.of(zone);
    }

    /** How many postings can still be read today. */
    public int left(Instant now) {
        return left(now, limit);
    }

    /** The same, with another limit: only for a round started by hand. */
    public int left(Instant now, int limit) {
        int paidToday = analysisDayRepository.findById(dayOf(now)).map(AnalysisDay::getPaidAnswers).orElse(0);
        return Math.max(0, limit - paidToday);
    }

    /** Claude answered: it is paid, even if the answer cannot be used. */
    @Transactional
    public void countPaidAnswer(Instant now) {
        LocalDate day = dayOf(now);
        AnalysisDay analysisDay = analysisDayRepository.findById(day).orElseGet(() -> new AnalysisDay(day));
        analysisDay.addPaidAnswer();
        analysisDayRepository.save(analysisDay);
    }

    public int value() {
        return limit;
    }

    private LocalDate dayOf(Instant now) {
        return LocalDate.ofInstant(now, zone);
    }
}
