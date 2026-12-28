package io.github.luigiiorio.jobfinder.results;

import java.util.regex.Pattern;

/**
 * The title of an ad as the site shows it: without "(m/f/d)", "(all genders)" and the like, which say that the job is for everybody and
 * make a long list hard to read. Everything else stays. In the database there is always the title of the company.
 */
final class CleanTitle {

    /** One letter for each gender, in many languages: at least a woman (f, w) and a man (m, h), in any order. So "I/O" and "UI/UX" stay. */
    private static final String LETTER = "(?:nb|divers|div|[mfwhdxi*])";
    private static final String LETTERS = "(?=[^\\s)\\]]*[fw])(?=[^\\s)\\]]*[mh])" + LETTER + "(?:[/|,.]" + LETTER + "){1,4}";
    private static final String MARK = "(?:" + LETTERS + "|(?:all|alle|any) genders?)";

    private static final int ANY_CASE = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** "gn" is "for every gender" in German. Only in brackets: alone it could be something else. */
    private static final Pattern IN_BRACKETS = Pattern.compile("\\s*[(\\[]\\s*(?:gn|" + MARK + ")\\s*[)\\]]", ANY_CASE);
    /** Without brackets it can have a dash or a comma before it, that goes away too. */
    private static final Pattern ALONE = Pattern.compile("(?:\\s*[-–—|,]\\s*|\\s+)" + MARK + "(?=$|[\\s,)\\]])", ANY_CASE);
    private static final Pattern LEFT_AT_THE_END = Pattern.compile("[\\s\\-–—|,]+$");

    private CleanTitle() {
    }

    static String of(String title) {
        // "Engineer (m/f/d)- Berlin" keeps a space before the dash
        String clean = IN_BRACKETS.matcher(title).replaceAll(mark -> "-–—".indexOf(title.charAt(Math.min(mark.end(), title.length() - 1))) >= 0 ? " " : "");
        clean = ALONE.matcher(clean).replaceAll("");
        if (clean.equals(title)) {
            return title;
        }
        clean = LEFT_AT_THE_END.matcher(clean).replaceAll("").strip();
        return clean.isEmpty() ? title : clean;
    }
}
