package io.github.luigiiorio.jobfinder.analysis;

import java.text.Normalizer;
import java.util.Locale;

import io.github.luigiiorio.jobfinder.posting.JobPosting;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/** The text of a posting as Claude reads it: title, location and description, without HTML. */
record JobText(String title, String location, String description) {

    private static final String BLOCKS = "br, p, div, li, ul, ol, tr, h1, h2, h3, h4, h5, h6";

    static JobText of(JobPosting posting) {
        return of(posting.getTitle(), posting.getLocation(), posting.getDescription());
    }

    static JobText of(String title, String location, String html) {
        return new JobText(title, location, plainText(html));
    }

    /** Is this sentence in the posting? Spaces, upper/lower case, punctuation and formatting do not count. */
    boolean contains(String sentence) {
        String wanted = onlyLetters(sentence);
        return !wanted.isEmpty()
                && (onlyLetters(title).contains(wanted) || onlyLetters(location).contains(wanted)
                        || onlyLetters(description).contains(wanted));
    }

    private static String plainText(String html) {
        Document document = Jsoup.parse(html);
        document.select(BLOCKS).after("\n"); // otherwise the items of a list become one long sentence
        return document.wholeText().replaceAll("[\\h]+", " ").replaceAll("\\s*\\n\\s*", "\n").strip();
    }

    /** Letters and digits, plus the signs that change the meaning: "5+ years", "C++", "C#". */
    private static String onlyLetters(String text) {
        StringBuilder letters = new StringBuilder(text.length());
        Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).codePoints()
                .filter(c -> Character.isLetterOrDigit(c) || c == '+' || c == '#')
                .forEach(letters::appendCodePoint);
        return letters.toString();
    }
}
