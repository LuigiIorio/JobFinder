package io.github.luigiiorio.jobfinder.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Analysis.WorkMode;
import io.github.luigiiorio.jobfinder.filter.FilterResult.Answer;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/** What the user is looking for. The rules, with their reasons, are in docs/02-requirements.md. */
@Entity
public class FilterSettings {

    static final int ONLY_ROW = 1;

    @Id
    private Integer id = ONLY_ROW;

    // Never both. Both empty: all the allowed countries
    private List<String> countries = List.of();
    private List<String> cities = List.of();
    @Enumerated(EnumType.STRING)
    private FilterMode locationMode = FilterMode.STRICT;

    private Integer minYears;
    private Integer maxYears;
    @Enumerated(EnumType.STRING)
    private FilterMode yearsMode = FilterMode.WEAK;

    @Enumerated(EnumType.STRING)
    private List<Seniority> levels = List.of();
    @Enumerated(EnumType.STRING)
    private FilterMode levelMode = FilterMode.WEAK;

    private List<String> languages = List.of();
    @Enumerated(EnumType.STRING)
    private FilterMode languagesMode = FilterMode.WEAK;

    @Enumerated(EnumType.STRING)
    private FilterMode relocationMode = FilterMode.OFF;

    public void searchEverywhere() {
        countries = List.of();
        cities = List.of();
    }

    public void searchCountries(List<String> codes) {
        countries = List.copyOf(codes);
        cities = List.of();
    }

    /** @param mode what to do with the jobs that are not remote and name only the country */
    public void searchCities(List<String> names, FilterMode mode) {
        if (mode == FilterMode.OFF) {
            throw new IllegalArgumentException("Location is mandatory: it cannot be off");
        }
        countries = List.of();
        cities = List.copyOf(names);
        locationMode = mode;
    }

    /** @param min null for no minimum, max null for no maximum */
    public void filterYears(Integer min, Integer max, FilterMode mode) {
        if (min != null && max != null && min > max) {
            throw new IllegalArgumentException("The minimum years are more than the maximum");
        }
        minYears = min;
        maxYears = max;
        yearsMode = mode;
    }

    public void filterLevels(List<Seniority> wanted, FilterMode mode) {
        levels = List.copyOf(wanted);
        levelMode = mode;
    }

    /** @param spoken the languages the user speaks */
    public void filterLanguages(List<String> spoken, FilterMode mode) {
        languages = List.copyOf(spoken);
        languagesMode = mode;
    }

    public void filterRelocation(FilterMode mode) {
        relocationMode = mode;
    }

    /** One result for each filter, always in the same order. The place of the posting must be known. */
    public List<FilterResult> check(Analysis facts) {
        List<FilterResult> results = new ArrayList<>();
        results.add(new FilterResult(FilterName.LOCATION, locationMode, location(facts)));
        boolean yearsChosen = minYears != null || maxYears != null;
        results.add(result(FilterName.YEARS, yearsMode, yearsChosen, () -> years(facts.getMinYears())));
        // The years are a fact, the level is an estimate: when the years already judge the ad, the level does not count
        boolean judgedByYears = yearsChosen && yearsMode != FilterMode.OFF && facts.getMinYears() != null;
        results.add(result(FilterName.LEVEL, levelMode, !levels.isEmpty() && !judgedByYears,
                () -> facts.getSeniority() == null ? Answer.UNKNOWN : answer(levels.contains(facts.getSeniority()))));
        results.add(result(FilterName.LANGUAGES, languagesMode, !languages.isEmpty(),
                () -> facts.getRequiredLanguages().isEmpty() ? Answer.UNKNOWN
                        : answer(languages.containsAll(facts.getRequiredLanguages()))));
        results.add(result(FilterName.RELOCATION, relocationMode, true,
                () -> facts.getResidenceRequired() == null ? Answer.UNKNOWN : answer(!facts.getResidenceRequired())));
        return results;
    }

    private static FilterResult result(FilterName filter, FilterMode mode, boolean used, Supplier<Answer> answer) {
        return new FilterResult(filter, mode, used && mode != FilterMode.OFF ? answer.get() : Answer.NOT_USED);
    }

    private Answer location(Analysis facts) {
        boolean anywhere = facts.getCountries().contains(AllowedCountries.ANYWHERE);
        if (!countries.isEmpty()) {
            return answer(anywhere || countries.stream().anyMatch(facts.getCountries()::contains));
        }
        if (cities.isEmpty()) {
            return Answer.NOT_USED;
        }
        if (namesOneOfMyCities(facts)) {
            return Answer.YES;
        }
        boolean sameCountry = cities.stream().map(Cities::countryOf).anyMatch(facts.getCountries()::contains);
        if (facts.getWorkMode() == WorkMode.REMOTE) {
            return answer(anywhere || sameCountry); // it can be done living in that city
        }
        // Not remote: with no city it could be the one I want, or another one of the same country
        return anywhere || sameCountry && facts.getCities().isEmpty() ? Answer.UNKNOWN : Answer.NO;
    }

    /** False for a remote job found only because it can be done living in one of the cities. */
    public boolean namesOneOfMyCities(Analysis facts) {
        return facts.getCities().stream().anyMatch(city -> cities.stream().anyMatch(wanted -> Cities.same(wanted, city)));
    }

    private Answer years(Integer asked) {
        if (asked == null) {
            return Answer.UNKNOWN;
        }
        return answer((minYears == null || asked >= minYears) && (maxYears == null || asked <= maxYears));
    }

    private static Answer answer(boolean yes) {
        return yes ? Answer.YES : Answer.NO;
    }

    public List<String> getCountries() {
        return countries;
    }

    public List<String> getCities() {
        return cities;
    }

    public FilterMode getLocationMode() {
        return locationMode;
    }

    public Integer getMinYears() {
        return minYears;
    }

    public Integer getMaxYears() {
        return maxYears;
    }

    public FilterMode getYearsMode() {
        return yearsMode;
    }

    public List<Seniority> getLevels() {
        return levels;
    }

    public FilterMode getLevelMode() {
        return levelMode;
    }

    public List<String> getLanguages() {
        return languages;
    }

    public FilterMode getLanguagesMode() {
        return languagesMode;
    }

    public FilterMode getRelocationMode() {
        return relocationMode;
    }
}
