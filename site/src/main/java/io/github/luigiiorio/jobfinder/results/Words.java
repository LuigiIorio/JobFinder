package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.ProgrammingLanguage;
import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/** The facts of a posting in words. Null means that the ad does not say it. */
final class Words {

    private Words() {
    }

    /** "Paris, Berlin (France, Germany)". Only the allowed places: from "London, Warsaw" it says "Warsaw (Poland)". */
    static String place(Analysis facts) {
        if (AllowedCountries.isOutside(facts.getCountries())) {
            return "outside the countries of JobFinder";
        }
        String cities = String.join(", ", shownCities(facts));
        String countries = countries(facts.getCountries().stream().filter(AllowedCountries::isAllowed).toList());
        return Stream.of(cities, countries).filter(text -> !text.isEmpty())
                .reduce((first, second) -> first + " (" + second + ")").orElse(null);
    }

    /** Where the place comes from. Null if the sentence of the ad names a place that is not shown. */
    static Origin placeOrigin(Analysis facts) {
        Origin origin = facts.facts().origins().get(Fact.PLACE);
        if (origin == null || LocationFilter.namesOutsidePlace(origin.evidence())) {
            return null;
        }
        List<String> shown = shownCities(facts);
        return facts.getCities().stream().anyMatch(city -> !shown.contains(city) && origin.evidence().contains(city)) ? null : origin;
    }

    /** True if something about the place is not shown, because a visa is needed there. */
    static boolean leavesOutPlaces(Analysis facts) {
        return !AllowedCountries.isOutside(facts.getCountries())
                && (!facts.getCountries().stream().allMatch(AllowedCountries::isAllowed)
                || shownCities(facts).size() < facts.getCities().size()
                || facts.facts().origins().get(Fact.PLACE) != null && placeOrigin(facts) == null);
    }

    /**
     * Claude gives the cities without their country. If one of the countries is not allowed, a city that we do not know could be
     * there: it is left out, and its country is shown anyway.
     */
    private static List<String> shownCities(Analysis facts) {
        boolean allAllowed = facts.getCountries().stream().allMatch(AllowedCountries::isAllowed);
        return facts.getCities().stream().filter(city -> !LocationFilter.namesOutsidePlace(city)
                && (allAllowed || Cities.contains(city) || LocationFilter.isSurelyAllowed(city))).toList();
    }

    static String countries(List<String> codes) {
        return codes.stream().map(AllowedCountries::nameOf).collect(Collectors.joining(", "));
    }

    static String years(Analysis facts) {
        return facts.getMinYears() == null ? null : facts.getMinYears() + "+ years";
    }

    static String languages(Analysis facts) {
        List<String> choice = facts.getAlternativeLanguages();
        String needed = String.join(", ", facts.getRequiredLanguages().stream().filter(language -> !choice.contains(language)).toList());
        return Stream.of(needed, String.join(" or ", choice)).filter(text -> !text.isEmpty())
                .reduce((first, second) -> first + ", and " + second).orElse(null);
    }

    /** "Java, 3+ years", "Java or Kotlin", "Python (3+ years), and Go or Rust". Null if the ad requires none. */
    static String programmingLanguages(List<ProgrammingLanguage> languages) {
        if (languages.size() == 1 && languages.getFirst().minYears() != null) {
            return languages.getFirst().name() + ", " + languages.getFirst().minYears() + "+ years";
        }
        return Stream.of(inWords(languages, language -> !language.oneIsEnough(), ", "), inWords(languages, ProgrammingLanguage::oneIsEnough, " or "))
                .filter(text -> !text.isEmpty()).reduce((all, oneOf) -> all + ", and " + oneOf).orElse(null);
    }

    private static String inWords(List<ProgrammingLanguage> languages, Predicate<ProgrammingLanguage> which, String between) {
        return languages.stream().filter(which)
                .map(language -> language.minYears() == null ? language.name() : language.name() + " (" + language.minYears() + "+ years)")
                .collect(Collectors.joining(between));
    }

    static String relocation(Analysis facts) {
        if (facts.getResidenceRequired() == null) {
            return null;
        }
        return facts.getResidenceRequired() ? "For people already living there" : "Open to relocation";
    }

    static String workMode(WorkMode workMode) {
        return workMode == WorkMode.ONSITE ? "Office" : of(workMode);
    }

    /** FIXED_TERM -> "Fixed term" */
    static String of(Enum<?> value) {
        if (value == null) {
            return null;
        }
        String words = value.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }
}
