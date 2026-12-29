package io.github.luigiiorio.jobfinder.analysis;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.posting.WorkMode;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/**
 * The text of a posting as Claude reads it: title, location and description, without HTML.
 *
 * @param workMode what the company chose on its job page, in the word that Claude reads and copies. Null if there is nothing
 */
record JobText(String title, String location, WorkMode workMode, String description) {

    private static final String BLOCKS = "br, p, div, li, ul, ol, tr, h1, h2, h3, h4, h5, h6";
    /** In characters. Claude is paid by the length of the ad, and the longest real ones are about half of this. The rest is not read. */
    static final int LONGEST = 60_000;
    private static final List<String> WORK_MODE_NAMES = List.of("", "work_mode", "Work mode on the job page");

    JobText(String title, String location, String description) {
        this(title, location, null, description);
    }

    static JobText of(Reading reading) {
        return of(reading.getTitle(), reading.getLocation(), reading.getBoardWorkMode(), reading.getDescription());
    }

    static JobText of(String title, String location, String html) {
        return of(title, location, null, html);
    }

    static JobText of(String title, String location, WorkMode workMode, String html) {
        return new JobText(title, location, workMode, plainText(html));
    }

    /** "Remote", "Hybrid" or "Office". Null if the job page does not say it. */
    String workModeInWords() {
        return workMode == null ? null : switch (workMode) {
            case REMOTE -> "Remote";
            case HYBRID -> "Hybrid";
            case ONSITE -> "Office";
        };
    }

    /** Is this only the word that the company chose on the job page? Claude copies it alone, or with its name. */
    boolean isTheWorkModeOfTheJobPage(String sentence) {
        return workMode != null && WORK_MODE_NAMES.stream().anyMatch(name -> onlyLetters(name + workModeInWords()).equals(onlyLetters(sentence)));
    }

    /** Does the text say it, and not only the fields of the job page? */
    boolean isInTheText(String sentence) {
        return onlyLetters(description).contains(onlyLetters(sentence));
    }

    /** Is this sentence in the posting? Spaces, upper/lower case, punctuation and formatting do not count. */
    boolean contains(String sentence) {
        String wanted = onlyLetters(sentence);
        return !wanted.isEmpty()
                && (onlyLetters(title).contains(wanted) || onlyLetters(location).contains(wanted)
                        || onlyLetters(description).contains(wanted));
    }

    /**
     * Where this name first appears in the posting as a whole word: Java is not JavaScript, C is not C++.
     * The same upper/lower case wins, so Go is not the verb. A name written in another way in the ad comes last.
     */
    int positionOf(String name) {
        String word = "(?<![\\p{L}\\d])" + Pattern.quote(name) + "(?![\\p{L}\\d+#])";
        String posting = title + "\n" + location + "\n" + description;
        Matcher sameCase = Pattern.compile(word).matcher(posting);
        if (sameCase.find()) {
            return sameCase.start();
        }
        Matcher anyCase = Pattern.compile(word, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(posting);
        return anyCase.find() ? anyCase.start() : Integer.MAX_VALUE;
    }

    private static String plainText(String html) {
        Document document = Jsoup.parse(html);
        document.select(BLOCKS).after("\n"); // otherwise the items of a list become one long sentence
        String text = document.wholeText().replaceAll("[\\h]+", " ").replaceAll("\\s*\\n\\s*", "\n").strip();
        return text.length() <= LONGEST ? text : text.substring(0, LONGEST);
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
