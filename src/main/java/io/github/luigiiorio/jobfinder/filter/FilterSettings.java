package io.github.luigiiorio.jobfinder.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.filter.FilterResult.Answer;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * What a visitor is looking for. The rules, with their reasons, are in docs/02-requirements.md.
 * Where it is kept: VisitorFilters.
 */
public class FilterSettings {

    // Never both. Both empty: all the allowed countries
    private List<String> countries = List.of();
    private List<String> cities = List.of();
    private FilterMode locationMode = FilterMode.STRICT;

    private Integer minYears;
    private Integer maxYears;
    private FilterMode yearsMode = FilterMode.WEAK;

    private List<Seniority> levels = List.of();
    private List<String> languages = List.of();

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

    /** @param wanted empty: the filter is off */
    public void filterLevels(List<Seniority> wanted) {
        levels = List.copyOf(wanted);
    }

    /** @param spoken the languages the user speaks. Empty: the filter is off */
    public void filterLanguages(List<String> spoken) {
        languages = List.copyOf(spoken);
    }

    public void filterRelocation(FilterMode mode) {
        relocationMode = mode;
    }

    /**
     * One result for each filter, always in the same order. The place of the posting must be known.
     *
     * @param workMode not always the one of the facts: when the text does not say it, the job board can
     */
    public List<FilterResult> check(Analysis facts, WorkMode workMode) {
        return check(facts, workMode, facts.getSeniority());
    }

    /** @param level not always the one of the facts: the same job in many places has one level */
    public List<FilterResult> check(Analysis facts, WorkMode workMode, Seniority level) {
        List<FilterResult> results = new ArrayList<>();
        results.add(new FilterResult(FilterName.LOCATION, location(facts, workMode), locationMode == FilterMode.STRICT));
        boolean yearsChosen = minYears != null || maxYears != null;
        results.add(result(FilterName.YEARS, yearsMode, yearsChosen, () -> years(facts.getMinYears())));
        // The years are a fact, the level is an estimate: when the years already judge the ad, the level does not count
        boolean judgedByYears = yearsChosen && yearsMode != FilterMode.OFF && facts.getMinYears() != null;
        results.add(new FilterResult(FilterName.LEVEL, judgedByYears ? Answer.NOT_USED : level(level), false));
        results.add(new FilterResult(FilterName.LANGUAGES, languages(facts), false));
        results.add(result(FilterName.RELOCATION, relocationMode, true,
                () -> facts.getResidenceRequired() == null ? Answer.UNKNOWN : answer(!facts.getResidenceRequired())));
        return results;
    }

    private static FilterResult result(FilterName filter, FilterMode mode, boolean used, Supplier<Answer> answer) {
        return new FilterResult(filter, used && mode != FilterMode.OFF ? answer.get() : Answer.NOT_USED, mode == FilterMode.STRICT);
    }

    private Answer location(Analysis facts, WorkMode workMode) {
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
        if (workMode == WorkMode.REMOTE) {
            return answer(anywhere || sameCountry); // it can be done living in that city
        }
        // Not remote: with no city it could be the one I want, or another one of the same country
        return anywhere || sameCountry && facts.getCities().isEmpty() ? Answer.UNKNOWN : Answer.NO;
    }

    /** False for a remote job found only because it can be done living in one of the cities. */
    public boolean namesOneOfMyCities(Analysis facts) {
        return facts.getCities().stream().anyMatch(city -> cities.stream().anyMatch(wanted -> Cities.same(wanted, city)));
    }

    /** All the languages of the ad are needed, but only one where the ad gives a choice. */
    private Answer languages(Analysis facts) {
        if (languages.isEmpty()) {
            return Answer.NOT_USED;
        }
        if (facts.getRequiredLanguages().isEmpty()) {
            return Answer.UNKNOWN;
        }
        List<String> choice = facts.getAlternativeLanguages();
        return answer(facts.getRequiredLanguages().stream().allMatch(language -> languages.contains(language) || choice.contains(language))
                && (choice.isEmpty() || choice.stream().anyMatch(languages::contains)));
    }

    private Answer level(Seniority estimated) {
        if (levels.isEmpty()) {
            return Answer.NOT_USED;
        }
        return estimated == null ? Answer.UNKNOWN : answer(levels.contains(estimated));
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

    public List<String> getLanguages() {
        return languages;
    }

    public FilterMode getRelocationMode() {
        return relocationMode;
    }
}
