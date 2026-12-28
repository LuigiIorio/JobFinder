package io.github.luigiiorio.jobfinder.results;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;

/**
 * How old a job is, on its card. It counts from the day that gives the order of the list (AnalyzedPosting.newSince), so the ages always
 * go from the newest to the oldest.
 *
 * @param text "Today", "3 days ago", "2 weeks ago"
 * @param date the whole date. If the ad came to us later than it was published, both dates
 */
record Age(String text, String date) {

    static Age of(AnalyzedPosting posting, Instant now, ZoneId zone) {
        LocalDate since = LocalDate.ofInstant(posting.newSince(), zone);
        LocalDate published = LocalDate.ofInstant(posting.publishedAt(), zone);
        String date = "Published " + JobCard.DATE.format(published);
        return new Age(inWords(ChronoUnit.DAYS.between(since, LocalDate.ofInstant(now, zone))),
                since.equals(published) ? date : "Here since " + JobCard.DATE.format(since) + ". " + date);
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
