package io.github.luigiiorio.jobfinder.results;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.filter.FilterMode;
import io.github.luigiiorio.jobfinder.filter.FilterName;
import io.github.luigiiorio.jobfinder.filter.FilterResult;
import io.github.luigiiorio.jobfinder.filter.FilterResult.Answer;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;

/**
 * One line of the table on the posting page: what the user asked, what the ad says and where that comes from.
 *
 * @param asked   null if the filter is not used
 * @param says    null if the ad does not say it
 * @param origin  where the fact comes from, null if the ad does not say it
 * @param outcome how the two match, in words
 */
record FilterRow(String filter, String asked, String says, Origin origin, Answer answer, String outcome) {

    static List<FilterRow> of(AnalyzedPosting posting, FilterSettings settings) {
        Analysis facts = posting.analysis();
        return settings.check(facts, posting.workMode()).stream().map(result -> of(result, facts, settings)).toList();
    }

    private static FilterRow of(FilterResult result, Analysis facts, FilterSettings settings) {
        String asked = asked(result.filter(), settings);
        return switch (result.filter()) {
            case LOCATION -> foundBecauseRemote(result, facts, settings)
                    ? new FilterRow(result.filter().label(), asked, Words.place(facts), facts.facts().origins().get(Fact.PLACE),
                            result.answer(), "Matches: it is remote, you can do it from there")
                    : row(result, asked, Words.place(facts), facts, Fact.PLACE);
            case YEARS -> row(result, asked, Words.years(facts), facts, Fact.MIN_YEARS);
            case LEVEL -> row(result, asked, Words.of(facts.getSeniority()), facts, Fact.SENIORITY);
            case LANGUAGES -> row(result, asked, Words.languages(facts), facts, Fact.LANGUAGES);
            case RELOCATION -> row(result, asked, Words.relocation(facts), facts, Fact.RESIDENCE);
        };
    }

    private static boolean foundBecauseRemote(FilterResult result, Analysis facts, FilterSettings settings) {
        return result.answer() == Answer.YES && !settings.getCities().isEmpty() && !settings.namesOneOfMyCities(facts);
    }

    /** All the filters in use, in words: "Berlin (strict)", "At most 3 years (weak)". */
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
            case RELOCATION -> withMode("Relocation possible", settings.getRelocationMode());
        };
    }

    private static FilterRow row(FilterResult result, String asked, String says, Analysis facts, Fact fact) {
        return new FilterRow(result.filter().label(), asked, says, facts.facts().origins().get(fact), result.answer(),
                outcome(result, asked != null));
    }

    private static String outcome(FilterResult result, boolean asked) {
        String notSaid = "The ad does not say " + result.filter().missing();
        return switch (result.answer()) {
            case YES -> "Matches";
            case NO -> "Does not match";
            case UNKNOWN -> notSaid + (result.passes() ? ": shown, because the filter is weak"
                    : ": hidden, because the filter is strict");
            case NOT_USED -> result.filter() == FilterName.LEVEL && asked ? "Not used: the ad says the years" : "No filter";
        };
    }

    private static String location(FilterSettings settings) {
        if (!settings.getCities().isEmpty()) {
            return withMode(String.join(", ", settings.getCities()), settings.getLocationMode());
        }
        return settings.getCountries().isEmpty() ? "All the allowed countries" : Words.countries(settings.getCountries());
    }

    private static String years(FilterSettings settings) {
        Integer min = settings.getMinYears();
        Integer max = settings.getMaxYears();
        if (min == null && max == null) {
            return null;
        }
        String range = min == null ? "At most " + max : max == null ? "At least " + min : min + " to " + max;
        return withMode(range + " years", settings.getYearsMode());
    }

    private static String levels(FilterSettings settings) {
        return settings.getLevels().isEmpty() ? null : withMode(
                settings.getLevels().stream().map(Words::of).collect(Collectors.joining(", ")), settings.getLevelMode());
    }

    private static String languages(FilterSettings settings) {
        return settings.getLanguages().isEmpty() ? null
                : withMode(String.join(", ", settings.getLanguages()), settings.getLanguagesMode());
    }

    private static String withMode(String value, FilterMode mode) {
        return mode == FilterMode.OFF ? null : value + " (" + mode.name().toLowerCase(Locale.ROOT) + ")";
    }
}
