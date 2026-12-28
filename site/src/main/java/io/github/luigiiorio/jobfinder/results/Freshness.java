package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * When the app last checked that a posting is still on the job board, always in days.
 *
 * @param late true if the posting may be closed by now: the last scheduled sync of the company did not work, and it was not checked today
 */
record Freshness(String text, boolean late) {

    static Freshness of(Instant lastSeenAt, boolean lastSyncFailed, Instant now, ZoneId zone) {
        long days = ChronoUnit.DAYS.between(LocalDate.ofInstant(lastSeenAt, zone), LocalDate.ofInstant(now, zone));
        String text = days <= 0 ? "Checked today" : days == 1 ? "Checked yesterday" : "Checked " + days + " days ago";
        return new Freshness(text, lastSyncFailed && days > 0);
    }
}
