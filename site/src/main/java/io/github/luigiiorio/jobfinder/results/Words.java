package io.github.luigiiorio.jobfinder.results;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.AdCities;
import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Moving;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.analysis.ProgrammingLanguage;
import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.city.City;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/** The facts of a posting in words. Null means that the ad does not say it. */
final class Words {

    static final String LANGUAGES = "Languages";
    static final String WORK_MODE = "Work mode";
    static final String RELOCATION = "Relocation";
    static final String RELOCATION_WELCOME = "Relocation welcome";
    static final String MUST_LIVE_THERE = "Must already live there";

    private Words() {
    }

    /** The names of the facts about which the ad contradicts itself. */
    static List<String> unclear(Analysis facts) {
        Map<Fact, String> names = new EnumMap<>(Map.of(Fact.LANGUAGES, LANGUAGES, Fact.WORK_MODE, WORK_MODE, Fact.RESIDENCE, RELOCATION));
        return names.entrySet().stream().filter(name -> !facts.sidesOf(name.getKey()).isEmpty()).map(Map.Entry::getValue).toList();
    }

    /**
     * "Paris, Berlin (France, Germany)". Only the allowed places: from "London, Warsaw" it says "Warsaw (Poland)".
     * "Berlin (Germany) or anywhere in the EU, Switzerland": next to "anywhere in the EU" its countries say nothing more, except where a
     * city is. Some ads name twenty.
     */
    static String place(Analysis facts) {
        if (AllowedCountries.isOutside(facts.getCountries())) {
            return "outside the countries of JobFinder";
        }
        List<String> cities = facts.citiesWithoutVisa().stream().map(city -> AdCities.inEnglish(city, facts.getCountries())).distinct().toList();
        List<String> allowed = facts.getCountries().stream().filter(AllowedCountries::isAllowed).toList();
        if (allowed.contains(AllowedCountries.ANYWHERE)) {
            return anywhereInTheEu(cities, allowed.stream().filter(country -> !country.equals(AllowedCountries.ANYWHERE)).toList());
        }
        return withCountries(cities, allowed);
    }

    private static String anywhereInTheEu(List<String> cities, List<String> countries) {
        List<String> ofTheCities = cities.size() == 1 && countries.size() == 1 ? countries
                : countries.stream().filter(country -> AdCities.of(cities, countries, null).cities().stream().map(City::country).anyMatch(country::equals)).toList();
        List<String> outside = countries.stream().filter(country -> !AllowedCountries.isInTheEu(country) && !ofTheCities.contains(country)).toList();
        String anywhere = Stream.of(AllowedCountries.nameOf(AllowedCountries.ANYWHERE), countries(outside)).filter(text -> !text.isEmpty())
                .collect(Collectors.joining(", "));
        return cities.isEmpty() ? anywhere : withCountries(cities, ofTheCities) + " or " + anywhere;
    }

    /** Null if there is nothing to say. */
    private static String withCountries(List<String> cities, List<String> countries) {
        return Stream.of(String.join(", ", cities), countries(countries)).filter(text -> !text.isEmpty())
                .reduce((first, second) -> first + " (" + second + ")").orElse(null);
    }

    /** Where the place comes from. Null if the sentence of the ad names a place that is not shown. */
    static Origin placeOrigin(Analysis facts) {
        Origin origin = facts.facts().origins().get(Fact.PLACE);
        if (origin == null || LocationFilter.namesOutsidePlace(origin.evidence())) {
            return null;
        }
        List<String> shown = facts.citiesWithoutVisa();
        return facts.getCities().stream().anyMatch(city -> !shown.contains(city) && origin.evidence().contains(city)) ? null : origin;
    }

    /** True if something about the place is not shown, because a visa is needed there. */
    static boolean leavesOutPlaces(Analysis facts) {
        return !AllowedCountries.isOutside(facts.getCountries())
                && (!facts.getCountries().stream().allMatch(AllowedCountries::isAllowed)
                || facts.citiesWithoutVisa().size() < facts.getCities().size()
                || facts.facts().origins().get(Fact.PLACE) != null && placeOrigin(facts) == null);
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

    static String relocation(Moving moving) {
        return moving == null ? null : moving == Moving.WELCOME ? RELOCATION_WELCOME : MUST_LIVE_THERE;
    }

    /** "Senior", or "Mid or Senior". */
    static String levels(List<Seniority> levels) {
        return levels.isEmpty() ? null : levels.stream().map(Words::of).collect(Collectors.joining(" or "));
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
