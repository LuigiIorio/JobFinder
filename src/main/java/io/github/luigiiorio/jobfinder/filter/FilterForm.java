package io.github.luigiiorio.jobfinder.filter;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * The filters as the user fills them in on the page. What was not ticked is null.
 *
 * @param where only the list it names is used, so countries and cities are never mixed
 */
record FilterForm(Where where, List<String> countries, List<String> cities, FilterMode locationMode,
                  Integer minYears, Integer maxYears, FilterMode yearsMode,
                  List<Seniority> levels, FilterMode levelMode,
                  List<String> languages, FilterMode languagesMode, FilterMode relocationMode) {

    enum Where {
        EVERYWHERE, COUNTRIES, CITIES
    }

    /** Values that are not among the choices of the page are left out. */
    void applyTo(FilterSettings settings) {
        switch (where) {
            case EVERYWHERE -> settings.searchEverywhere();
            case COUNTRIES -> settings.searchCountries(among(AllowedCountries.CODES, countries));
            case CITIES -> settings.searchCities(among(
                    Cities.all().values().stream().flatMap(List::stream).collect(Collectors.toSet()), cities), locationMode);
        }
        settings.filterYears(minYears, maxYears, yearsMode);
        settings.filterLevels(levels == null ? List.of() : levels, levelMode);
        settings.filterLanguages(among(Set.copyOf(FilterChoices.LANGUAGES), languages), languagesMode);
        settings.filterRelocation(relocationMode);
    }

    private static List<String> among(Set<String> choices, List<String> chosen) {
        return chosen == null ? List.of() : chosen.stream().filter(choices::contains).distinct().toList();
    }
}
