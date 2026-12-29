package io.github.luigiiorio.jobfinder.results;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Seniority;
import io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting;

/**
 * Many companies publish one ad for each place, for the same job. Two ads are the same job if they have the same company and
 * title, and at least half of the technologies in common. The title is not enough: MongoDB has four different jobs called
 * "Senior Software Engineer".
 */
final class SameJob {

    private SameJob() {
    }

    /** The ads of the same job together. The jobs are in the order of their first ad, and so are the ads of each job. */
    static List<List<AnalyzedPosting>> group(List<AnalyzedPosting> ads) {
        List<List<AnalyzedPosting>> jobs = new ArrayList<>();
        Map<String, List<List<AnalyzedPosting>>> byTitle = new LinkedHashMap<>();
        for (AnalyzedPosting ad : ads) {
            List<List<AnalyzedPosting>> sameTitle = byTitle.computeIfAbsent(ResultsService.nameOf(ad).sameJob(), title -> new ArrayList<>());
            List<AnalyzedPosting> job = sameTitle.stream()
                    .filter(other -> similar(technologies(other.getFirst()), technologies(ad)))
                    .findFirst().orElse(null);
            if (job == null) {
                job = new ArrayList<>();
                sameTitle.add(job);
                jobs.add(job);
            }
            job.add(ad);
        }
        return jobs;
    }

    /**
     * A company can publish the same job on two job boards, for example while it moves from one to the other. In our list it is there
     * twice with the same name, and here each place of the job stays once. The one that the app found first stays, so the link does
     * not change.
     * Two ads of the same job board are never copies: the company wants both.
     *
     * @param first the one to keep of two copies, whatever its age. In the list the marked one: a job already hidden or applied to does
     *              not come back with the other copy
     */
    static List<AnalyzedPosting> withoutCopies(List<AnalyzedPosting> job, Predicate<AnalyzedPosting> first) {
        if (job.stream().map(AnalyzedPosting::companyId).distinct().count() < 2) {
            return job;
        }
        List<AnalyzedPosting> kept = new ArrayList<>();
        job.stream().sorted(Comparator.comparing((AnalyzedPosting ad) -> !first.test(ad)).thenComparing(AnalyzedPosting::id))
                .filter(ad -> kept.stream().noneMatch(other -> !other.companyId().equals(ad.companyId()) && places(other).equals(places(ad))))
                .forEach(kept::add);
        return job.stream().filter(kept::contains).toList();
    }

    private static Set<String> places(AnalyzedPosting ad) {
        Set<String> places = new HashSet<>(ad.analysis().getCountries());
        places.addAll(ad.analysis().getCities());
        return places;
    }

    /**
     * The level is an estimate of the AI, and it can change from one ad to the other. The job is the same, so it has one level:
     * the most frequent, and the highest if two are equally frequent. "Mid or Senior" is an answer like the others, and between "Mid" and
     * "Senior". Empty if no ad has one.
     */
    static List<Seniority> levels(List<AnalyzedPosting> ads) {
        Map<List<Seniority>, Long> times = ads.stream().map(ad -> ad.analysis().getLevels()).filter(levels -> !levels.isEmpty())
                .collect(Collectors.groupingBy(levels -> levels, Collectors.counting()));
        return times.entrySet().stream()
                .max(Map.Entry.<List<Seniority>, Long>comparingByValue()
                        .thenComparing(levels -> levels.getKey().stream().mapToInt(Seniority::ordinal).average().orElseThrow()))
                .map(Map.Entry::getKey).orElse(List.of());
    }

    private static Collection<String> technologies(AnalyzedPosting ad) {
        return ad.analysis().getTechStack().stream().map(technology -> technology.toLowerCase(Locale.ROOT)).toList();
    }

    /** The AI can miss some of them in one of the ads, so they do not have to be all the same. */
    private static boolean similar(Collection<String> some, Collection<String> others) {
        Set<String> all = new HashSet<>(some);
        all.addAll(others);
        Set<String> inBoth = new HashSet<>(some);
        inBoth.retainAll(new HashSet<>(others));
        return inBoth.size() * 2 >= all.size();
    }
}
