package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;

/**
 * How old a job is, on its card. It counts from the published date, like the order of the list and "Last 24 hours": the ages always go
 * from the newest to the oldest.
 *
 * @param text "Today", "3 days ago", "2 weeks ago"
 * @param date the whole date
 */
record Age(String text, String date) {

    static Age of(AnalyzedPosting posting, Instant now, ZoneId zone) {
        LocalDate published = LocalDate.ofInstant(posting.publishedAt(), zone);
        return new Age(inWords(ChronoUnit.DAYS.between(published, LocalDate.ofInstant(now, zone))), "Published " + JobCard.DATE.format(published));
    }

    static String inWords(long days) {
        if (days <= 0) {
            return "Today";
        }
        if (days == 1) {
            return "Yesterday";
        }
        if (days < 7) {
            return days + " days ago";
        }
        if (days < 60) {
            return ago(days / 7, "week");
        }
        return days < 365 ? ago(days / 30, "month") : ago(days / 365, "year");
    }

    private static String ago(long number, String what) {
        return number + " " + what + (number == 1 ? "" : "s") + " ago";
    }
}
