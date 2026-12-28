package io.github.luigiiorio.jobfinder.results;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.filter.FilterMode;
import io.github.luigiiorio.jobfinder.filter.FilterName;
import io.github.luigiiorio.jobfinder.filter.FilterResult;
import io.github.luigiiorio.jobfinder.filter.FilterResult.Answer;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.sync.LocationFilter;

/**
 * One line of the table on the posting page: what the user asked, what the ad says and where that comes from.
 *
 * @param asked   null if the filter is not used
 * @param says    null if the ad does not say it
 * @param origin  where the fact comes from, null if the ad does not say it
 * @param outcome how the two match, in words
 * @param placesLeftOut the ad names places where a visa is needed, and they are not shown
 */
record FilterRow(String filter, String asked, String says, Origin origin, Answer answer, String outcome, boolean placesLeftOut) {

    /** What the page says when the level is not the one the AI estimated for this ad. */
    private static final Origin LEVEL_OF_THE_JOB = new Origin(Origin.Source.INFERRED, "It is the level of the same job in its other places.");

    /** @param level not always the one of the ad: SameJob.level */
    static List<FilterRow> of(AnalyzedPosting posting, Seniority level, FilterSettings settings) {
        Analysis facts = posting.analysis();
        return settings.check(facts, posting.workMode(), level).stream().map(result -> of(result, facts, level, settings)).toList();
    }

    private static FilterRow of(FilterResult result, Analysis facts, Seniority level, FilterSettings settings) {
        String asked = asked(result.filter(), settings);
        return switch (result.filter()) {
            case LOCATION -> new FilterRow(result.filter().label(), asked, Words.place(facts), Words.placeOrigin(facts), result.answer(),
                    foundBecauseRemote(result, facts, settings) ? "Matches: it is remote, you can do it from there" : outcome(result, asked != null),
                    Words.leavesOutPlaces(facts));
            case YEARS -> row(result, asked, Words.years(facts), facts, Fact.MIN_YEARS);
            case LEVEL -> level == facts.getSeniority() ? row(result, asked, Words.of(level), facts, Fact.SENIORITY)
                    : new FilterRow(result.filter().label(), asked, Words.of(level), LEVEL_OF_THE_JOB, result.answer(), outcome(result, asked != null), false);
            case LANGUAGES -> row(result, asked, Words.languages(facts), facts, Fact.LANGUAGES);
            case RELOCATION -> row(result, asked, Words.relocation(facts), facts, Fact.RESIDENCE);
        };
    }

    private static boolean foundBecauseRemote(FilterResult result, Analysis facts, FilterSettings settings) {
        return result.answer() == Answer.YES && !settings.getCities().isEmpty() && !settings.namesOneOfMyCities(facts);
    }

    /** All the filters in use, in words: "Berlin", "At most 3 years, or not stated", "English". */
    static List<String> inUse(FilterSettings settings) {
        return Arrays.stream(FilterName.values()).map(filter -> asked(filter, settings)).filter(Objects::nonNull).toList();
    }

    /** Null if the filter is not used. */
    private static String asked(FilterName filter, FilterSettings settings) {
        return switch (filter) {
            case LOCATION -> location(settings);
            case YEARS -> years(settings);
            case LEVEL -> levels(settings);
            case LANGUAGES -> languages(settings);
            case RELOCATION -> withMode("Relocation possible", settings.getRelocationMode(), ", or not stated");
        };
    }

    private static FilterRow row(FilterResult result, String asked, String says, Analysis facts, Fact fact) {
        Origin origin = facts.facts().origins().get(fact);
        boolean namesOutsidePlace = origin != null && LocationFilter.namesOutsidePlace(origin.evidence());
        return new FilterRow(result.filter().label(), asked, says, namesOutsidePlace ? null : origin, result.answer(),
                outcome(result, asked != null), namesOutsidePlace);
    }

    private static String outcome(FilterResult result, boolean asked) {
        String notSaid = "The ad does not say " + result.filter().missing();
        return switch (result.answer()) {
            case YES -> "Matches";
            case NO -> "Does not match";
            case UNKNOWN -> notSaid + switch (result.filter()) {
                case LEVEL, LANGUAGES -> ": shown anyway";
                case LOCATION, YEARS, RELOCATION -> result.passes() ? ": shown anyway"
                        : ": hidden, as you chose";
            };
            case NOT_USED -> result.filter() == FilterName.LEVEL && asked ? "Not used: the ad says the years" : "No filter";
        };
    }

    private static String location(FilterSettings settings) {
        if (!settings.getCities().isEmpty()) {
            return withMode(String.join(", ", settings.getCities()), settings.getLocationMode(), ", or only the country");
        }
        return settings.getCountries().isEmpty() ? "All countries" : Words.countries(settings.getCountries());
    }

    private static String years(FilterSettings settings) {
        Integer min = settings.getMinYears();
        Integer max = settings.getMaxYears();
        if (min == null && max == null) {
            return null;
        }
        String range = min == null ? "At most " + max : max == null ? "At least " + min : min + " to " + max;
        return withMode(range + " years", settings.getYearsMode(), ", or not stated");
    }

    private static String levels(FilterSettings settings) {
        return settings.getLevels().isEmpty() ? null
                : settings.getLevels().stream().map(Words::of).collect(Collectors.joining(", "));
    }

    private static String languages(FilterSettings settings) {
        return settings.getLanguages().isEmpty() ? null : String.join(", ", settings.getLanguages());
    }

    /** @param orSilent what weak mode shows too */
    private static String withMode(String value, FilterMode mode, String orSilent) {
        return switch (mode) {
            case STRICT -> value;
            case WEAK -> value + orSilent;
            case OFF -> null;
        };
    }
}
