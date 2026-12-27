package io.github.luigiiorio.jobfinder.results;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/** The facts of a posting in words. Null means that the ad does not say it. */
final class Words {

    private Words() {
    }

    /** "Paris, Berlin (France, Germany)" */
    static String place(Analysis facts) {
        String cities = String.join(", ", facts.getCities());
        return Stream.of(cities, countries(facts.getCountries())).filter(text -> !text.isEmpty())
                .reduce((first, second) -> first + " (" + second + ")").orElse(null);
    }

    static String countries(List<String> codes) {
        return codes.stream().map(AllowedCountries::nameOf).collect(Collectors.joining(", "));
    }

    static String years(Analysis facts) {
        return facts.getMinYears() == null ? null : facts.getMinYears() + "+ years";
    }

    static String languages(Analysis facts) {
        return facts.getRequiredLanguages().isEmpty() ? null : String.join(", ", facts.getRequiredLanguages());
    }

    static String relocation(Analysis facts) {
        if (facts.getResidenceRequired() == null) {
            return null;
        }
        return facts.getResidenceRequired() ? "Must already live there" : "Possible";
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
