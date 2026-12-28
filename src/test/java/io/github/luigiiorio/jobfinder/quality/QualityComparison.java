package io.github.luigiiorio.jobfinder.quality;

import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.analysis.Analysis;
import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.Fact;
import io.github.luigiiorio.jobfinder.analysis.Facts;
import io.github.luigiiorio.jobfinder.analysis.Origin;
import io.github.luigiiorio.jobfinder.filter.Cities;
import io.github.luigiiorio.jobfinder.filter.FilterMode;
import io.github.luigiiorio.jobfinder.filter.FilterResult;
import io.github.luigiiorio.jobfinder.filter.FilterSettings;
import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import io.github.luigiiorio.jobfinder.posting.WorkMode;
import io.github.luigiiorio.jobfinder.results.Verdict;

/**
 * Compares my answers with the ones of Claude. An ad is correct only if all the facts of the score are the same:
 * a mistake that changes nothing with my filters can hide a job from somebody who uses other ones.
 *
 * @param postings how many ads there are to compare
 * @param ads      the ones that can be compared: judged by me and read by Claude
 */
record QualityComparison(int postings, List<Ad> ads) {

    /** The goal: at least 9 out of 10. */
    static final int GOAL_PERCENT = 90;

    /** All the facts but the level: it is an estimate, so it is only reported. */
    static final List<JudgedFact> IN_THE_SCORE = Stream.of(JudgedFact.values()).filter(fact -> fact != JudgedFact.SENIORITY).toList();

    /** Only for information: does the ad end in the same way in a real search? */
    static final List<Search> SEARCHES = List.of(
            new Search("Anywhere", "all the allowed countries, up to 3 years, junior or mid, speaks English and Italian, has to move there",
                    juniorOrMid()),
            new Search("Berlin", "the same, but only in Berlin", inBerlin()));

    record Search(String name, String description, FilterSettings filters) {
    }

    /**
     * One ad with both answers.
     *
     * @param claude  null if the answer of Claude cannot be used: the app would put the ad in "needs review"
     * @param problem why it cannot be used, null if it can
     * @param blind   I judged it without seeing the answers of Claude
     */
    record Ad(int number, String title, String company, boolean blind, Facts mine, Facts claude, String problem) {

        boolean correct() {
            return claude != null && wrongAnswers().isEmpty();
        }

        /** The facts of the score with two different answers. */
        List<Difference> wrongAnswers() {
            return IN_THE_SCORE.stream().flatMap(fact -> difference(fact).stream()).toList();
        }

        /** Empty if the level is the same, or if the answer of Claude cannot be used. */
        Optional<Difference> levelDifference() {
            return difference(JudgedFact.SENIORITY);
        }

        boolean sameResult() {
            return SEARCHES.stream().allMatch(this::sameResult);
        }

        boolean sameResult(Search search) {
            Verdict withClaude = claude == null ? Verdict.NEEDS_REVIEW : verdict(claude, search.filters());
            return verdict(mine, search.filters()) == withClaude;
        }

        private Optional<Difference> difference(JudgedFact fact) {
            return claude == null || same(fact, fact.of(mine), fact.of(claude)) ? Optional.empty()
                    : Optional.of(new Difference(fact, fact.of(mine), fact.of(claude), claude.origins().get(originOf(fact))));
        }
    }

    /** @param origin where Claude found its answer, null if it says that the ad does not say it */
    record Difference(JudgedFact fact, List<String> mine, List<String> claude, Origin origin) {
    }

    /** How many ads out of how many. */
    record Score(long good, int total) {

        boolean reachesTheGoal() {
            return total > 0 && good * 100 >= (long) total * GOAL_PERCENT;
        }
    }

    Score score() {
        return score(ads);
    }

    static Score score(List<Ad> ads) {
        return new Score(ads.stream().filter(Ad::correct).count(), ads.size());
    }

    /** The ones judged without the answers of Claude, or all the others. */
    List<Ad> ads(boolean blind) {
        return ads.stream().filter(ad -> ad.blind() == blind).toList();
    }

    /** A score on half of the ads says nothing about the goal. */
    boolean complete() {
        return postings > 0 && ads.size() == postings;
    }

    /** My answers, written like the ones of Claude. */
    static Facts toFacts(Map<JudgedFact, List<String>> answers) {
        String years = one(answers, JudgedFact.MIN_YEARS);
        String level = one(answers, JudgedFact.SENIORITY);
        String mode = one(answers, JudgedFact.WORK_MODE);
        return new Facts(yesOrNo(one(answers, JudgedFact.SOFTWARE_DEVELOPER)), answers.get(JudgedFact.COUNTRIES),
                answers.get(JudgedFact.CITIES), years == null ? null : Integer.valueOf(years),
                level == null ? null : Seniority.valueOf(level), answers.get(JudgedFact.LANGUAGES),
                yesOrNo(one(answers, JudgedFact.RESIDENCE)), mode == null ? null : WorkMode.valueOf(mode),
                null, List.of(), Map.of());
    }

    private static String one(Map<JudgedFact, List<String>> answers, JudgedFact fact) {
        List<String> answer = answers.get(fact);
        return answer.isEmpty() ? null : answer.getFirst();
    }

    private static Boolean yesOrNo(String answer) {
        return answer == null ? null : Boolean.valueOf(answer);
    }

    /** The same steps as ResultsService: first the rules of every search, then the filters. */
    private static Verdict verdict(Facts facts, FilterSettings filters) {
        Analysis analysis = new Analysis(mock(JobPosting.class));
        analysis.update(facts, "none", Instant.EPOCH);
        Verdict verdict = Verdict.of(analysis, AnalysisStatus.DONE);
        return verdict == Verdict.PASS && !filters.check(analysis, facts.workMode()).stream().allMatch(FilterResult::passes)
                ? Verdict.FAIL : verdict;
    }

    /** The order does not count, and Kraków is Krakow. */
    private static boolean same(JudgedFact fact, List<String> mine, List<String> claude) {
        return contains(fact, mine, claude) && contains(fact, claude, mine);
    }

    private static boolean contains(JudgedFact fact, List<String> all, List<String> some) {
        return some.stream().allMatch(value -> fact == JudgedFact.CITIES
                ? all.stream().anyMatch(city -> Cities.same(city, value)) : all.contains(value));
    }

    private static Fact originOf(JudgedFact fact) {
        return switch (fact) {
            case SOFTWARE_DEVELOPER -> Fact.SOFTWARE_DEVELOPER;
            case COUNTRIES, CITIES -> Fact.PLACE;
            case WORK_MODE -> Fact.WORK_MODE;
            case MIN_YEARS -> Fact.MIN_YEARS;
            case SENIORITY -> Fact.SENIORITY;
            case LANGUAGES -> Fact.LANGUAGES;
            case RESIDENCE -> Fact.RESIDENCE;
        };
    }

    private static FilterSettings juniorOrMid() {
        FilterSettings filters = new FilterSettings();
        filters.filterYears(null, 3, FilterMode.WEAK);
        filters.filterLevels(List.of(Seniority.JUNIOR, Seniority.MID), FilterMode.WEAK);
        filters.filterLanguages(List.of("English", "Italian"), FilterMode.WEAK);
        filters.filterRelocation(FilterMode.WEAK);
        return filters;
    }

    private static FilterSettings inBerlin() {
        FilterSettings filters = juniorOrMid();
        filters.searchCities(List.of("Berlin"), FilterMode.STRICT);
        return filters;
    }
}
