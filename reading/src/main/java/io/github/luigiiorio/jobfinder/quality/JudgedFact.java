package io.github.luigiiorio.jobfinder.quality;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Side;
import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/** The facts I judge: the ones that decide which ads the filters show. An answer is a list, empty if the ad does not say it. */
enum JudgedFact {

    SOFTWARE_DEVELOPER, COUNTRIES, CITIES, WORK_MODE, MIN_YEARS, SENIORITY, LANGUAGES, RESIDENCE;

    private static final Set<String> COUNTRY_CODES = Set.of(Locale.getISOCountries());

    /** Before the two answers of an ad that contradicts itself. */
    private static final String NOT_CLEAR = "not clear: ";

    /** What Claude says, written like my answers. If the ad is not clear it is one answer with its sides, different from both. */
    List<String> of(Facts facts) {
        List<Side> sides = facts.unclear().getOrDefault(origin(), List.of());
        if (!sides.isEmpty()) {
            return List.of(NOT_CLEAR + sides.stream().map(side -> words(side.says().stream().sorted().toList())).distinct().sorted()
                    .collect(Collectors.joining(" / ")));
        }
        return switch (this) {
            case SOFTWARE_DEVELOPER -> oneOrNone(facts.softwareDeveloper());
            case COUNTRIES -> facts.countries();
            case CITIES -> facts.cities();
            case WORK_MODE -> oneOrNone(facts.workMode());
            case MIN_YEARS -> oneOrNone(facts.minYears());
            case SENIORITY -> Stream.of(facts.seniority(), facts.otherSeniority()).filter(Objects::nonNull).sorted().map(Seniority::name).toList();
            case LANGUAGES -> facts.requiredLanguages();
            case RESIDENCE -> oneOrNone(facts.residenceRequired());
        };
    }

    /** Can this be an answer? */
    boolean accepts(List<String> answer) {
        return switch (this) {
            case COUNTRIES -> answer.stream().allMatch(code -> code.equals(AllowedCountries.ANYWHERE) || COUNTRY_CODES.contains(code));
            case CITIES, LANGUAGES -> answer.stream().noneMatch(String::isBlank);
            case SOFTWARE_DEVELOPER, RESIDENCE -> oneOf(answer, List.of("true", "false"));
            case WORK_MODE -> oneOf(answer, List.of(WorkMode.values()));
            case SENIORITY -> oneOf(answer, List.of(Seniority.values()));
            case MIN_YEARS -> answer.size() <= 1 && answer.stream().allMatch(years -> years.matches("[12]?\\d|30"));
        };
    }

    /** The order does not count, and Kraków is Krakow. */
    boolean same(List<String> one, List<String> other) {
        return contains(one, other) && contains(other, one);
    }

    private boolean contains(List<String> all, List<String> some) {
        return some.stream().allMatch(value -> this == CITIES
                ? all.stream().anyMatch(city -> Cities.same(city, value)) : all.contains(value));
    }

    /** The fact of the analysis that says where the answer comes from. */
    Fact origin() {
        return switch (this) {
            case SOFTWARE_DEVELOPER -> Fact.SOFTWARE_DEVELOPER;
            case COUNTRIES, CITIES -> Fact.PLACE;
            case WORK_MODE -> Fact.WORK_MODE;
            case MIN_YEARS -> Fact.MIN_YEARS;
            case SENIORITY -> Fact.SENIORITY;
            case LANGUAGES -> Fact.LANGUAGES;
            case RESIDENCE -> Fact.RESIDENCE;
        };
    }

    /** Its name in the reports. */
    String question() {
        return switch (this) {
            case SOFTWARE_DEVELOPER -> "Software developer";
            case COUNTRIES -> "Countries";
            case CITIES -> "Cities";
            case WORK_MODE -> "Home or office";
            case MIN_YEARS -> "Minimum years";
            case SENIORITY -> "Level";
            case LANGUAGES -> "Languages required";
            case RESIDENCE -> "Must already live there";
        };
    }

    /** An answer in the reports. */
    String words(List<String> answer) {
        if (answer.isEmpty()) {
            return "not stated";
        }
        if (answer.getFirst().startsWith(NOT_CLEAR)) {
            return answer.getFirst();
        }
        return switch (this) {
            case COUNTRIES -> answer.stream().map(QualityService::countryName).collect(Collectors.joining(", "));
            case SOFTWARE_DEVELOPER, RESIDENCE -> answer.contains("true") ? "yes" : "no";
            case SENIORITY -> String.join(" or ", answer);
            default -> String.join(", ", answer);
        };
    }

    private static boolean oneOf(List<String> answer, List<?> possible) {
        return answer.size() <= 1 && possible.stream().map(Object::toString).toList().containsAll(answer);
    }

    private static List<String> oneOrNone(Object value) {
        return value == null ? List.of() : List.of(value.toString());
    }
}
