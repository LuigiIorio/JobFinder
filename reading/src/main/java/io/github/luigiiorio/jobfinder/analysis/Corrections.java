package io.github.luigiiorio.jobfinder.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.luigiiorio.jobfinder.filter.FilterChoices;

/**
 * The known mistakes of Claude that we can correct without asking it again. They hold for every new answer, and by command for the ads
 * already read (FactsCorrection). Only the clear cases: when in doubt the answer of Claude stays.
 */
final class Corrections {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    /** Then the two languages are a wish, or say how the company is: they are not what the candidate needs. */
    private static final Pattern NOT_ASKED = Pattern.compile("\\b(?:plus|advantage|bonus|nice|ideally|prefer\\w*|desirable|asset|beneficial|vorteil\\w*"
            + "|wünschenswert|idealerweise|gerne?|atout|souhait\\w*|appréci\\w*|deseable|valorable|preferibil\\w*|gradit\\w*|mile widzian\\w*|atut\\w*"
            + "|environment|teams?|company|culture|umgebung|umfeld|équipe|both|bilingual)\\b", FLAGS);
    private static final String LANGUAGE = "\\b(" + String.join("|", FilterChoices.LANGUAGES) + ")\\b";
    /** "Norwegian and/or English", "Ukrainian/Russian", but not the end of a longer list: "Dutch, French or English". */
    private static final Pattern ONE_OF_TWO = Pattern.compile("(?<!,\\s{0,3})" + LANGUAGE + "\\s*(?:\\band/or\\b|\\bor\\b|/)\\s*" + LANGUAGE, FLAGS);

    private Corrections() {
    }

    /** @return the same facts, if there is nothing to correct */
    static Facts correct(Facts facts, JobText text) {
        return withTheOtherLanguage(withoutGuessedResidence(LocationField.correct(facts, text)));
    }

    /**
     * "The job is remote only in Poland, so one must live there": who moves there can do it too. That one must already live there counts only
     * if the ad says it. It was the reason of 10 of the 11 ads where Claude inferred it, and all 10 were wrong (29 December 2026).
     */
    private static Facts withoutGuessedResidence(Facts facts) {
        Origin origin = facts.origins().get(Fact.RESIDENCE);
        boolean guessed = Boolean.TRUE.equals(facts.residenceRequired()) && origin != null && origin.source() == Origin.Source.INFERRED;
        return guessed ? facts.withoutResidence() : facts;
    }

    /** "Norwegian and/or English": Claude sometimes gives only one of the two, and who speaks the other one loses the job. */
    private static Facts withTheOtherLanguage(Facts facts) {
        Origin origin = facts.origins().get(Fact.LANGUAGES);
        if (origin == null || origin.source() != Origin.Source.STATED || NOT_ASKED.matcher(origin.evidence()).find()) {
            return facts;
        }
        List<String> languages = new ArrayList<>(facts.requiredLanguages());
        Matcher choice = ONE_OF_TWO.matcher(origin.evidence());
        while (choice.find()) {
            String first = nameOf(choice.group(1));
            String second = nameOf(choice.group(2));
            if (languages.contains(first) != languages.contains(second)) {
                languages.add(languages.contains(first) ? second : first);
            }
        }
        return languages.size() == facts.requiredLanguages().size() ? facts : facts.withRequiredLanguages(languages);
    }

    /** With the capital letter, as in the filters. */
    private static String nameOf(String language) {
        return FilterChoices.LANGUAGES.stream().filter(language::equalsIgnoreCase).findFirst().orElseThrow();
    }
}
