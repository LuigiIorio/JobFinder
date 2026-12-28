package io.github.luigiiorio.jobfinder.filter;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * The filters as the visitor fills them in on the page, and as their browser or their account keeps them (VisitorFilters).
 * Both can be changed by hand, so what is not among the choices of the page is left out. Modes can be null.
 *
 * @param where only the list it names is kept, so countries and cities are never mixed
 */
record FilterForm(Where where, List<String> countries, List<String> cities, FilterMode locationMode,
                  Integer minYears, Integer maxYears, FilterMode yearsMode,
                  List<Seniority> levels, List<String> languages, FilterMode relocationMode) {

    private static final Set<String> CITIES = Cities.all().values().stream().flatMap(List::stream)
            .collect(Collectors.toUnmodifiableSet());

    enum Where {
        EVERYWHERE, COUNTRIES, CITIES
    }

    FilterForm {
        where = where == null ? Where.EVERYWHERE : where;
        countries = where == Where.COUNTRIES ? among(AllowedCountries.CODES, countries) : List.of();
        cities = where == Where.CITIES ? among(CITIES, cities) : List.of();
        levels = levels == null ? List.of() : levels.stream().distinct().toList();
        languages = among(Set.copyOf(FilterChoices.LANGUAGES), languages);
    }

    boolean impossibleYears() {
        return minYears != null && maxYears != null && minYears > maxYears;
    }

    FilterForm withLevels(List<Seniority> others) {
        return new FilterForm(where, countries, cities, locationMode, minYears, maxYears, yearsMode, others, languages, relocationMode);
    }

    FilterForm withLanguages(List<String> others) {
        return new FilterForm(where, countries, cities, locationMode, minYears, maxYears, yearsMode, levels, others, relocationMode);
    }

    FilterSettings toSettings() {
        FilterSettings settings = new FilterSettings();
        switch (where) {
            case EVERYWHERE -> settings.searchEverywhere();
            case COUNTRIES -> settings.searchCountries(countries);
            case CITIES -> settings.searchCities(cities, or(locationMode, settings.getLocationMode()));
        }
        settings.filterYears(minYears, maxYears, or(yearsMode, settings.getYearsMode()));
        settings.filterLevels(levels);
        settings.filterLanguages(languages);
        settings.filterRelocation(or(relocationMode, settings.getRelocationMode()));
        return settings;
    }

    private static FilterMode or(FilterMode chosen, FilterMode modeAtTheStart) {
        return chosen == null ? modeAtTheStart : chosen;
    }

    private static List<String> among(Set<String> choices, List<String> chosen) {
        return chosen == null ? List.of() : chosen.stream().filter(choices::contains).distinct().toList();
    }
}
