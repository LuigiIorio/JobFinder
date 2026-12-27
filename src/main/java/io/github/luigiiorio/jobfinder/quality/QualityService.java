package io.github.luigiiorio.jobfinder.quality;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Analysis.WorkMode;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.QualityPosting;
import io.github.luigiiorio.jobfinder.analysis.QualityPostingRepository;
import io.github.luigiiorio.jobfinder.analysis.QualityReader;
import io.github.luigiiorio.jobfinder.analysis.QualityReading;
import io.github.luigiiorio.jobfinder.filter.FilterChoices;
import io.github.luigiiorio.jobfinder.posting.AllowedCountries;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.JobPostingRepository;
import io.github.luigiiorio.jobfinder.posting.SafeHtml;
import io.github.luigiiorio.jobfinder.quality.QualityPage.Choice;
import io.github.luigiiorio.jobfinder.quality.QualityPage.Field;
import io.github.luigiiorio.jobfinder.quality.QualityPage.Row;
import io.github.luigiiorio.jobfinder.quality.QualityPage.Step;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prepares the page where I judge the ads of the quality check, and saves what I say. */
@Service
class QualityService {

    /** One ad in five is judged without seeing Claude: a ready answer invites to say yes, and this tells how much. */
    static final int BLIND_EVERY = 5;

    private static final List<String> COMMON_LANGUAGES = List.of("English", "German", "French", "Spanish", "Italian", "Dutch", "Polish");
    private static final int MOST_COMMON_YEARS = 10;

    private final QualityPostingRepository qualityPostingRepository;
    private final QualityJudgmentRepository qualityJudgmentRepository;
    private final QualityReader qualityReader;
    private final JobPostingRepository jobPostingRepository;

    QualityService(QualityPostingRepository qualityPostingRepository, QualityJudgmentRepository qualityJudgmentRepository,
                   QualityReader qualityReader, JobPostingRepository jobPostingRepository) {
        this.qualityPostingRepository = qualityPostingRepository;
        this.qualityJudgmentRepository = qualityJudgmentRepository;
        this.qualityReader = qualityReader;
        this.jobPostingRepository = jobPostingRepository;
    }

    /** Thrown when there is no ad with this number. */
    static class NoSuchPosting extends RuntimeException {
    }

    /** The first ad that is not finished, or the first of all if there is nothing left to do. */
    int firstToJudge() {
        return steps(qualityPostingRepository.findAllByOrderById()).stream()
                .filter(step -> !step.state().equals("done")).map(Step::number).findFirst().orElse(1);
    }

    @Transactional(readOnly = true)
    QualityPage page(int number) {
        List<QualityPosting> postings = qualityPostingRepository.findAllByOrderById();
        QualityPosting posting = posting(postings, number);
        JobPosting original = jobPostingRepository.findById(posting.getJobPostingId()).orElseThrow();
        Map<Long, QualityReading> readings = qualityReader.readings();
        QualityReading reading = readings.get(posting.getId());
        boolean blind = isBlind(number);

        Facts claude = blind || reading == null ? null : reading.getFacts();
        String problem = blind || claude != null ? null
                : reading == null ? "Claude has not read this ad yet." : "Claude's answer cannot be used: " + reading.getProblem();
        // Without a reading I would judge it blind by mistake: better to wait
        List<Row> rows = blind || reading != null ? rows(posting, claude) : List.of();
        BigDecimal dollars = readings.values().stream().map(QualityReading::getDollars).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new QualityPage(number, posting.getTitle(), original.getCompany().getName(), posting.getLocation(),
                original.getUrl(), SafeHtml.of(posting.getDescription()), blind, problem, rows, steps(postings),
                readings.size(), dollars);
    }

    @Transactional
    void judge(int number, Map<JudgedFact, List<String>> answers) {
        QualityPosting posting = posting(qualityPostingRepository.findAllByOrderById(), number);
        QualityReading reading = qualityReader.readings().get(posting.getId());
        boolean sawClaude = !isBlind(number) && reading != null && reading.getFacts() != null;
        answers.forEach((fact, answer) -> {
            if (!fact.accepts(answer)) {
                throw new IllegalArgumentException("Not an answer for " + fact + ": " + answer);
            }
            QualityJudgment judgment = qualityJudgmentRepository.findByQualityPostingIdAndFact(posting.getId(), fact)
                    .orElseGet(() -> new QualityJudgment(posting.getId(), fact));
            judgment.answer(answer, sawClaude, Instant.now());
            qualityJudgmentRepository.save(judgment);
        });
    }

    private static QualityPosting posting(List<QualityPosting> postings, int number) {
        if (number < 1 || number > postings.size()) {
            throw new NoSuchPosting();
        }
        return postings.get(number - 1);
    }

    private static boolean isBlind(int number) {
        return number % BLIND_EVERY == 0;
    }

    private List<Step> steps(List<QualityPosting> postings) {
        Map<Long, Long> judged = qualityJudgmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(QualityJudgment::getQualityPostingId, Collectors.counting()));
        return IntStream.rangeClosed(1, postings.size()).mapToObj(number -> {
            long facts = judged.getOrDefault(postings.get(number - 1).getId(), 0L);
            String state = facts == JudgedFact.values().length ? "done" : facts > 0 ? "started" : "to do";
            return new Step(number, state, isBlind(number));
        }).toList();
    }

    /** The questions, each with the rule Claude follows too: without the same rules the two cannot be compared. */
    private List<Row> rows(QualityPosting posting, Facts claude) {
        Map<JudgedFact, List<String>> mine = new EnumMap<>(JudgedFact.class);
        qualityJudgmentRepository.findByQualityPostingId(posting.getId())
                .forEach(judgment -> mine.put(judgment.getFact(), judgment.getAnswer()));
        Form form = new Form(claude, mine);
        String location = posting.getLocation();
        FilterChoices all = FilterChoices.all();

        List<Row> rows = new ArrayList<>();
        rows.add(form.row("Is it a job for a software developer?",
                "Yes also for DevOps, data engineering, machine learning and test automation. No for analysts, hardware, sales, support, and managers who mainly lead people.",
                Fact.SOFTWARE_DEVELOPER,
                form.one(JudgedFact.SOFTWARE_DEVELOPER, new Choice("true", "Yes"), new Choice("false", "No"))));
        rows.add(form.row("Where can the job be done?",
                "Every country and every city with an office. \"Anywhere in the EU\" if it is remote in the EU, in Europe or in the world.",
                Fact.PLACE,
                form.several(JudgedFact.COUNTRIES, "Countries", "all-countries",
                        Stream.concat(Stream.of(AllowedCountries.ANYWHERE), all.countries().stream()
                                .filter(country -> location.contains(country.name())).map(FilterChoices.Country::code)).toList(),
                        QualityService::countryName),
                form.several(JudgedFact.CITIES, "Cities", "all-cities",
                        all.countries().stream().flatMap(country -> country.cities().stream()).filter(location::contains).toList(),
                        Function.identity())));
        rows.add(form.row("From home or in the office?", "Hybrid: some days in the office.", Fact.WORK_MODE,
                form.one(JudgedFact.WORK_MODE, choices(WorkMode.values()))));
        rows.add(form.row("Minimum years of experience",
                "Only a number written in the ad. \"3-5 years\" is 3. With more numbers, the highest one that is required.",
                Fact.MIN_YEARS,
                form.one(JudgedFact.MIN_YEARS, years(claude, mine))));
        rows.add(form.row("Level",
                "From the responsibilities, more than from the title. If there are only the years: 0-2 junior, 3-5 mid, 6 or more senior.",
                Fact.SENIORITY,
                form.one(JudgedFact.SENIORITY, choices(Seniority.values()))));
        rows.add(form.row("Languages required",
                "Not the ones that are only a plus. An ad in English does not ask for English, unless a sentence says it. An ad all in another language asks for that language.",
                Fact.LANGUAGES,
                form.several(JudgedFact.LANGUAGES, "Languages", "all-languages", COMMON_LANGUAGES, Function.identity())));
        rows.add(form.row("Can you move there for the job?",
                "Possible if they help you move, or welcome people from abroad. Asking for the right to work in the EU is not a no: you have it.",
                Fact.RESIDENCE,
                form.one(JudgedFact.RESIDENCE, new Choice("false", "Yes, possible"), new Choice("true", "No, you must already live there"))));
        return rows;
    }

    static String countryName(String code) {
        return code.equals(AllowedCountries.ANYWHERE) ? "Anywhere in the EU" : AllowedCountries.nameOf(code);
    }

    /** REMOTE -> "Remote" */
    private static Choice[] choices(Enum<?>[] values) {
        return Stream.of(values).map(value -> new Choice(value.name(), value == WorkMode.ONSITE ? "In the office"
                : value.name().charAt(0) + value.name().substring(1).toLowerCase(Locale.ROOT))).toArray(Choice[]::new);
    }

    private static Choice[] years(Facts claude, Map<JudgedFact, List<String>> mine) {
        Stream<Integer> known = Stream.of(claude == null ? List.<String>of() : JudgedFact.MIN_YEARS.of(claude),
                mine.getOrDefault(JudgedFact.MIN_YEARS, List.of())).flatMap(List::stream).map(Integer::valueOf);
        return Stream.concat(Stream.concat(IntStream.rangeClosed(0, MOST_COMMON_YEARS).boxed(), Stream.of(12, 15)), known)
                .distinct().sorted().map(years -> new Choice(years.toString(), years.toString())).toArray(Choice[]::new);
    }

    /** Builds the rows with what is already known: my answers first, or else the ones of Claude. */
    private record Form(Facts claude, Map<JudgedFact, List<String>> mine) {

        Row row(String question, String rule, Fact fact, Field... fields) {
            return new Row(question, rule, List.of(fields), claude == null ? null : claude.origins().get(fact),
                    Stream.of(fields).allMatch(field -> mine.containsKey(field.fact())));
        }

        Field one(JudgedFact fact, Choice... choices) {
            return new Field(fact, null, false, chosen(fact), ofClaude(fact), List.of(choices), null);
        }

        /** The buttons: the most likely answers, plus the ones already chosen. The others are written by hand. */
        Field several(JudgedFact fact, String name, String more, Collection<String> likely, Function<String, String> label) {
            Set<String> values = new LinkedHashSet<>(likely);
            Stream.of(ofClaude(fact), chosen(fact)).filter(answer -> answer != null).forEach(values::addAll);
            return new Field(fact, name, true, chosen(fact), ofClaude(fact),
                    values.stream().map(value -> new Choice(value, label.apply(value))).toList(), more);
        }

        private List<String> chosen(JudgedFact fact) {
            return mine.containsKey(fact) ? mine.get(fact) : ofClaude(fact);
        }

        private List<String> ofClaude(JudgedFact fact) {
            return claude == null ? null : fact.of(claude);
        }
    }
}
