package io.github.luigiiorio.jobfinder.quality;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Analysis.WorkMode;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/** The facts I judge: the ones that decide which ads the filters show. An answer is a list, empty if the ad does not say it. */
enum JudgedFact {

    SOFTWARE_DEVELOPER, COUNTRIES, CITIES, WORK_MODE, MIN_YEARS, SENIORITY, LANGUAGES, RESIDENCE;

    private static final Set<String> COUNTRY_CODES = Set.of(Locale.getISOCountries());

    /** What Claude says, written like my answers. */
    List<String> of(Facts facts) {
        return switch (this) {
            case SOFTWARE_DEVELOPER -> oneOrNone(facts.softwareDeveloper());
            case COUNTRIES -> facts.countries();
            case CITIES -> facts.cities();
            case WORK_MODE -> oneOrNone(facts.workMode());
            case MIN_YEARS -> oneOrNone(facts.minYears());
            case SENIORITY -> oneOrNone(facts.seniority());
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

    private static boolean oneOf(List<String> answer, List<?> possible) {
        return answer.size() <= 1 && possible.stream().map(Object::toString).toList().containsAll(answer);
    }

    private static List<String> oneOrNone(Object value) {
        return value == null ? List.of() : List.of(value.toString());
    }
}
