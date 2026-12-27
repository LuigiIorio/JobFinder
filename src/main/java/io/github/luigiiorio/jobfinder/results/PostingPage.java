package io.github.luigiiorio.jobfinder.results;

import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 * Everything on the page of one posting.
 *
 * @param closed    the job is no longer on the company site
 * @param techStack all the technologies of the ad, the card has only the first ones
 * @param text      the ad as safe HTML
 */
record PostingPage(JobCard card, boolean closed, List<FilterRow> rows, List<String> techStack, String text) {

    private static final Safelist ONLY_FORMATTING = Safelist.basic().addTags("div", "h1", "h2", "h3", "h4", "h5", "h6");

    /** The ad is HTML written by somebody else: only its formatting is kept, no scripts, images, styles or forms. */
    static String safe(String html) {
        return Jsoup.clean(html, ONLY_FORMATTING);
    }
}
