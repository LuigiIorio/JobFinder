package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the languages of which one is enough: "Fluency in French or Spanish", "Ukrainian/Russian". Claude lists them all, so the choice is
 * read in the sentence it copied from the ad. In "English is required, German or French is a plus" there is no choice: only English is required.
 */
final class AlternativeLanguages {

    private static final String BETWEEN = "\\s+(?:(?:in|fluent|fluency|native|good|business|professional)\\s+)*";
    private static final String COMMA = "\\s*," + BETWEEN;
    private static final String SLASH = "\\s*/\\s*";
    private static final String OR = "\\s*,?\\s*(?:and/or|or|oder|ou|o)" + BETWEEN;
    /** "German/English, both fluent": there the slash is not a choice. */
    private static final Pattern BOTH = Pattern.compile("\\b(?:both|beide|beides)\\b", Pattern.CASE_INSENSITIVE);

    private AlternativeLanguages() {
    }

    /** Empty if all the required languages are needed. */
    static List<String> of(List<String> required, Origin origin) {
        if (required.size() < 2 || origin == null || origin.source() != Origin.Source.STATED) {
            return List.of();
        }
        String sentence = origin.evidence();
        String name = "\\b(?:" + required.stream().map(Pattern::quote).collect(Collectors.joining("|")) + ")\\b";
        String between = BOTH.matcher(sentence).find() ? COMMA : COMMA + "|" + SLASH;
        String last = BOTH.matcher(sentence).find() ? OR : OR + "|" + SLASH;
        Matcher choice = Pattern.compile(name + "(?:(?:" + between + ")" + name + ")*(?:" + last + ")" + name,
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(sentence);
        if (!choice.find()) {
            return List.of();
        }
        String languages = choice.group();
        return required.stream().filter(language -> Pattern.compile("\\b" + Pattern.quote(language) + "\\b", Pattern.CASE_INSENSITIVE)
                .matcher(languages).find()).toList();
    }
}
