package io.github.luigiiorio.jobfinder.analysis;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.AnswerSource;
import io.github.luigiiorio.jobfinder.analysis.PostingAnswer.Sourced;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.WorkMode;

/**
 * Turns Claude's answer into facts the app can show. Every sentence Claude says it copied must really be in the ad:
 * one made-up sentence makes the whole answer unusable. It cannot check what Claude inferred.
 */
final class AnswerChecker {

    private static final Set<String> COUNTRIES = Set.of(Locale.getISOCountries());
    private static final int MOST_YEARS = 30;

    private final JobText text;
    private final Map<Fact, Origin> origins = new EnumMap<>(Fact.class);
    private final Map<Fact, List<Side>> unclear = new EnumMap<>(Fact.class);

    private AnswerChecker(JobText text) {
        this.text = text;
    }

    static Facts check(PostingAnswer answer, JobText text) {
        return Corrections.correct(new AnswerChecker(text).toFacts(answer), text);
    }

    private Facts toFacts(PostingAnswer answer) {
        PostingAnswer.Place place = answer.place();
        List<String> countries = countries(place.countries());
        // If we know none of its countries, the place is unknown and the rest of the answer is good
        boolean placeKnown = known(Fact.PLACE, place, !place.countries().isEmpty()) && !countries.isEmpty();
        if (!placeKnown) {
            origins.remove(Fact.PLACE);
        }
        if (answer.softwareDeveloper().source() == AnswerSource.UNCLEAR || place.source() == AnswerSource.UNCLEAR) {
            // Without the role or the place the job would not be shown, and nobody would notice
            throw new UnusableAnswerException("Only the work mode, the languages and the residence can be not clear");
        }
        checkSides(answer);
        return new Facts(
                value(Fact.SOFTWARE_DEVELOPER, answer.softwareDeveloper(), answer.softwareDeveloper().value()),
                placeKnown ? countries : List.of(),
                placeKnown ? clean(place.cities()) : List.of(),
                years(value(Fact.MIN_YEARS, Origin.Source.STATED, answer.minYears().sentence(), answer.minYears().value())),
                value(Fact.SENIORITY, Origin.Source.INFERRED, answer.seniority().explanation(), answer.seniority().value()),
                known(Fact.LANGUAGES, answer.requiredLanguages(), !answer.requiredLanguages().languages().isEmpty())
                        ? clean(answer.requiredLanguages().languages()) : List.of(),
                value(Fact.RESIDENCE, answer.residenceRequired(), answer.residenceRequired().value()),
                workMode(answer.workMode()),
                value(Fact.CONTRACT_TYPE, answer.contractType(), answer.contractType().value()),
                // Only on the card, never in a filter: a name that is not in the ad is dropped, the rest is good
                // In the order of the ad, because the card shows only the first ones
                clean(answer.techStack()).stream().filter(text::contains)
                        .sorted(Comparator.comparingInt(text::positionOf)).toList(),
                programmingLanguages(answer.requiredProgrammingLanguages()),
                origins, otherLevel(answer.seniority()), unclear);
    }

    /** What the company chose on the job page is not what the text says: the site already knows it, and says where it comes from. */
    private WorkMode workMode(PostingAnswer.Mode answer) {
        boolean onlyOnTheJobPage = answer.source() == AnswerSource.STATED && text.isTheWorkModeOfTheJobPage(answer.evidence())
                && !text.contains(answer.evidence());
        return onlyOnTheJobPage ? null : value(Fact.WORK_MODE, answer, answer.value());
    }

    /** Only the level next to the first one: "Junior or Senior" helps nobody. */
    private static Seniority otherLevel(PostingAnswer.Level answer) {
        return answer.value().flatMap(level -> answer.otherValue().filter(other -> Math.abs(other.ordinal() - level.ordinal()) == 1)).orElse(null);
    }

    /** Where the ad contradicts itself there is no value, and the page shows both sentences: they must be in the ad like the others. */
    private void checkSides(PostingAnswer answer) {
        addSides(Fact.WORK_MODE, answer.workMode(), answer.workMode().sides().stream()
                .map(side -> side(List.of(side.says().name()), side.evidence())).toList());
        addSides(Fact.LANGUAGES, answer.requiredLanguages(), answer.requiredLanguages().sides().stream()
                .map(side -> side(clean(side.says()), side.evidence())).toList());
        addSides(Fact.RESIDENCE, answer.residenceRequired(), answer.residenceRequired().sides().stream()
                .map(side -> side(List.of(String.valueOf(side.says())), side.evidence())).toList());
    }

    private Side side(List<String> says, String evidence) {
        return text.isTheWorkModeOfTheJobPage(evidence) ? new Side(says, text.workModeInWords(), true)
                : new Side(says, evidence.strip(), !text.isInTheText(evidence));
    }

    private void addSides(Fact fact, Sourced answer, List<Side> sides) {
        if (answer.source() != AnswerSource.UNCLEAR) {
            return;
        }
        if (sides.stream().map(side -> Set.copyOf(side.says())).distinct().count() < 2 || sides.stream().anyMatch(side -> side.says().isEmpty())) {
            throw new UnusableAnswerException(fact + " is not clear but has not two different answers");
        }
        for (Side side : sides) {
            if (!text.contains(side.evidence()) && !(fact == Fact.WORK_MODE && text.isTheWorkModeOfTheJobPage(side.evidence()))) {
                throw new UnusableAnswerException(fact + ": this sentence is not in the ad: " + side.evidence());
            }
        }
        unclear.put(fact, sides);
    }

    /**
     * They are only shown, so a mistake here must not lose the ad: if the sentence is not in the ad this fact is unknown,
     * and the others stay.
     */
    private List<ProgrammingLanguage> programmingLanguages(PostingAnswer.ProgrammingLanguages answer) {
        List<PostingAnswer.RequiredLanguage> named = answer.languages().stream().filter(language -> !language.name().isBlank()).toList();
        if (named.isEmpty() || !text.contains(answer.sentence())) {
            return List.of();
        }
        origins.put(Fact.PROGRAMMING_LANGUAGES, new Origin(Origin.Source.STATED, answer.sentence().strip()));
        Map<String, ProgrammingLanguage> byName = new LinkedHashMap<>();
        for (PostingAnswer.RequiredLanguage language : named) {
            String name = LanguageName.of(language.name());
            Integer years = language.minYears().filter(number -> number > 0 && number <= MOST_YEARS).orElse(null);
            byName.merge(name, new ProgrammingLanguage(name, years, language.oneIsEnough()), AnswerChecker::together);
        }
        // One language alone is not a choice
        boolean choice = byName.values().stream().filter(ProgrammingLanguage::oneIsEnough).count() > 1;
        return byName.values().stream()
                .map(language -> new ProgrammingLanguage(language.name(), language.minYears(), choice && language.oneIsEnough())).toList();
    }

    /** The same language with two names, such as JavaScript and Node.js. If one of the two is needed, the language is needed. */
    private static ProgrammingLanguage together(ProgrammingLanguage first, ProgrammingLanguage second) {
        return new ProgrammingLanguage(first.name(), first.minYears() == null ? second.minYears() : first.minYears(),
                first.oneIsEnough() && second.oneIsEnough());
    }

    private <T> T value(Fact fact, Sourced answer, Optional<T> value) {
        return known(fact, answer, value.isPresent()) ? value.orElseThrow() : null;
    }

    /** For the facts whose source is always the same: without a value they are unknown. */
    private <T> T value(Fact fact, Origin.Source source, String evidence, Optional<T> value) {
        value.ifPresent(known -> addOrigin(fact, source, evidence));
        return value.orElse(null);
    }

    /** True if the posting says it or lets us understand it. A fact that is not clear is in "unclear", if it has its sides. */
    private boolean known(Fact fact, Sourced answer, boolean hasValue) {
        if (answer.source() == AnswerSource.NOT_STATED || answer.source() == AnswerSource.UNCLEAR) {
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

    /**
     * A code we do not know is left out, and the others stay: Kosovo has none in the list of Java, and Claude uses XK. All the
     * countries where the users need no visa are in the list, so they lose nothing.
     */
    private static List<String> countries(List<String> codes) {
        return clean(codes).stream().map(code -> code.toUpperCase(Locale.ROOT))
                .filter(code -> code.equals(AllowedCountries.ANYWHERE) || COUNTRIES.contains(code)).distinct().toList();
    }

    private static Integer years(Integer years) {
        if (years != null && (years < 0 || years > MOST_YEARS)) {
            throw new UnusableAnswerException(Fact.MIN_YEARS + ": not a possible number of years: " + years);
        }
        return years;
    }

    private static List<String> clean(List<String> names) {
        return names.stream().map(String::strip).filter(name -> !name.isEmpty()).distinct().toList();
    }
}
