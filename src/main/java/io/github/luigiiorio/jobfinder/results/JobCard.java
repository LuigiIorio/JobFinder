package io.github.luigiiorio.jobfinder.results;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;

/**
 * What the results page shows about one posting, already in words. A null fact means that the ad does not say it.
 *
 * @param found       when the app found it, null if it was already there when its company was added
 * @param textChanged the facts are about an older text, and the new one is not analyzed yet
 */
record JobCard(String title, String company, String url, String published, String found, Freshness freshness, boolean textChanged,
               String place, String years, String level, String languages, String workMode, String relocation,
               String contract, List<String> techStack) {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    static JobCard of(AnalyzedPosting posting, Freshness freshness, ZoneId zone) {
        Analysis facts = posting.analysis();
        return new JobCard(posting.title(), posting.company(), posting.url(),
                DATE.format(posting.publishedAt().atZone(zone)),
                posting.foundAfterFirstSync() ? DATE.format(posting.firstSeenAt().atZone(zone)) : null,
                freshness,
                posting.status() == AnalysisStatus.WAITING,
                place(facts),
                facts.getMinYears() == null ? null : facts.getMinYears() + "+ years",
                words(facts.getSeniority()),
                facts.getRequiredLanguages().isEmpty() ? null : String.join(", ", facts.getRequiredLanguages()),
                words(facts.getWorkMode()),
                relocation(facts.getResidenceRequired()),
                words(facts.getContractType()),
                facts.getTechStack());
    }

    /** "Paris, Berlin (France, Germany)" */
    private static String place(Analysis facts) {
        String cities = String.join(", ", facts.getCities());
        String countries = facts.getCountries().stream().map(JobCard::countryName).collect(Collectors.joining(", "));
        return Stream.of(cities, countries).filter(text -> !text.isEmpty())
                .reduce((first, second) -> first + " (" + second + ")").orElse(null);
    }

    private static String countryName(String code) {
        return code.equals(AllowedCountries.ANYWHERE) ? "anywhere in the EU"
                : Locale.of("", code).getDisplayCountry(Locale.ENGLISH);
    }

    private static String relocation(Boolean residenceRequired) {
        if (residenceRequired == null) {
            return null;
        }
        return residenceRequired ? "Must already live there" : "Possible";
    }

    /** FIXED_TERM -> "Fixed term" */
    private static String words(Enum<?> value) {
        if (value == null) {
            return null;
        }
        String words = value.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }
}
