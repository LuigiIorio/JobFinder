package io.github.luigiiorio.jobfinder.analysis;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.AnswerSource;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Sourced;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;

/**
 * Turns Claude's answer into facts the app can show. Every sentence Claude says it copied must really be in the ad:
 * one made-up sentence makes the whole answer unusable. It cannot check what Claude inferred.
 */
final class AnswerChecker {

    private static final Set<String> COUNTRIES = Set.of(Locale.getISOCountries());

    private final JobText text;
    private final Map<Fact, Origin> origins = new EnumMap<>(Fact.class);

    private AnswerChecker(JobText text) {
        this.text = text;
    }

    static Facts check(PostingAnswer answer, JobText text) {
        return new AnswerChecker(text).toFacts(answer);
    }

    private Facts toFacts(PostingAnswer answer) {
        PostingAnswer.Place place = answer.place();
        boolean placeKnown = known(Fact.PLACE, place, !place.countries().isEmpty());
        return new Facts(
                value(Fact.SOFTWARE_DEVELOPER, answer.softwareDeveloper(), answer.softwareDeveloper().value()),
                placeKnown ? countries(place.countries()) : List.of(),
                placeKnown ? clean(place.cities()) : List.of(),
                years(value(Fact.MIN_YEARS, Origin.Source.STATED, answer.minYears().sentence(), answer.minYears().value())),
                value(Fact.SENIORITY, Origin.Source.INFERRED, answer.seniority().explanation(), answer.seniority().value()),
                known(Fact.LANGUAGES, answer.requiredLanguages(), !answer.requiredLanguages().languages().isEmpty())
                        ? clean(answer.requiredLanguages().languages()) : List.of(),
                value(Fact.RESIDENCE, answer.residenceRequired(), answer.residenceRequired().value()),
                value(Fact.WORK_MODE, answer.workMode(), answer.workMode().value()),
                value(Fact.CONTRACT_TYPE, answer.contractType(), answer.contractType().value()),
                // Only on the card, never in a filter: a name that is not in the ad is dropped, the rest is good
                // In the order of the ad, because the card shows only the first ones
                clean(answer.techStack()).stream().filter(text::contains)
                        .sorted(Comparator.comparingInt(text::positionOf)).toList(),
                origins);
    }

    private <T> T value(Fact fact, Sourced answer, Optional<T> value) {
        return known(fact, answer, value.isPresent()) ? value.orElseThrow() : null;
    }

    /** For the facts whose source is always the same: without a value they are unknown. */
    private <T> T value(Fact fact, Origin.Source source, String evidence, Optional<T> value) {
        value.ifPresent(known -> addOrigin(fact, source, evidence));
        return value.orElse(null);
    }

    /** True if the posting says it or lets us understand it. */
    private boolean known(Fact fact, Sourced answer, boolean hasValue) {
        if (answer.source() == AnswerSource.NOT_STATED) {
            return false;
        }
        if (!hasValue) {
            throw new UnusableAnswerException(fact + " is " + answer.source() + " but has no value");
        }
        addOrigin(fact, Origin.Source.valueOf(answer.source().name()), answer.evidence());
        return true;
    }

    private void addOrigin(Fact fact, Origin.Source source, String evidence) {
        if (evidence.isBlank()) {
            throw new UnusableAnswerException(fact + " is " + source + " but has no evidence");
        }
        if (source == Origin.Source.STATED && !text.contains(evidence)) {
            throw new UnusableAnswerException(fact + ": this sentence is not in the ad: " + evidence);
        }
        origins.put(fact, new Origin(source, evidence.strip()));
    }

    private static List<String> countries(List<String> codes) {
        List<String> countries = clean(codes).stream().map(code -> code.toUpperCase(Locale.ROOT)).toList();
        for (String country : countries) {
            if (!country.equals(AllowedCountries.ANYWHERE) && !COUNTRIES.contains(country)) {
                throw new UnusableAnswerException(Fact.PLACE + ": not a country code: " + country);
            }
        }
        return countries;
    }

    private static Integer years(Integer years) {
        if (years != null && (years < 0 || years > 30)) {
            throw new UnusableAnswerException(Fact.MIN_YEARS + ": not a possible number of years: " + years);
        }
        return years;
    }

    private static List<String> clean(List<String> names) {
        return names.stream().map(String::strip).filter(name -> !name.isEmpty()).distinct().toList();
    }
}
