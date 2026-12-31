package io.github.luigiiorio.jobfinder.city;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * Germany has the most cities with the same name, and the first number of the post code says in which states they can be: "33790 Halle" is not the
 * one near Leipzig.
 */
final class GermanPostCodes {

    private static final Pattern A_POST_CODE = Pattern.compile("(?<!\\d)\\d{5}(?!\\d)");
    /** The first number, or the first two where the first alone is in too many states. */
    private static final Map<String, String> STATES = Map.ofEntries(Map.entry("0", "Saxony|Saxony-Anhalt|Thuringia|Brandenburg"),
            Map.entry("1", "Berlin|Brandenburg|Mecklenburg-Vorpommern"), Map.entry("2", "Hamburg|Bremen|Lower Saxony|Schleswig-Holstein|Mecklenburg-Vorpommern"),
            Map.entry("30", "Lower Saxony"), Map.entry("31", "Lower Saxony"), Map.entry("32", "North Rhine-Westphalia"), Map.entry("33", "North Rhine-Westphalia"),
            Map.entry("34", "Hesse|Lower Saxony|North Rhine-Westphalia"), Map.entry("35", "Hesse"), Map.entry("36", "Hesse|Thuringia"),
            Map.entry("37", "Lower Saxony|Hesse|Thuringia|North Rhine-Westphalia"), Map.entry("38", "Lower Saxony|Saxony-Anhalt"), Map.entry("39", "Saxony-Anhalt"),
            Map.entry("4", "North Rhine-Westphalia|Lower Saxony"), Map.entry("5", "North Rhine-Westphalia|Rhineland-Palatinate|Hesse"),
            Map.entry("6", "Hesse|Saarland|Rhineland-Palatinate|Baden-Württemberg|Bavaria"), Map.entry("7", "Baden-Württemberg|Rhineland-Palatinate"),
            Map.entry("8", "Bavaria|Baden-Württemberg"), Map.entry("9", "Bavaria|Thuringia"));

    private GermanPostCodes() {
    }

    /** Empty if there is none, or more than one. They are the names of the city list. */
    static Set<String> statesIn(String text) {
        List<String> codes = A_POST_CODE.matcher(text).results().map(MatchResult::group).distinct().toList();
        if (codes.size() != 1) {
            return Set.of();
        }
        String code = codes.getFirst();
        return Set.of(STATES.getOrDefault(code.substring(0, 2), STATES.getOrDefault(code.substring(0, 1), "")).split("\\|"));
    }
}
