package io.github.luigiiorio.jobfinder.results;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.analysis.Analysis.Seniority;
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
     * The level is an estimate of the AI, and it can change from one ad to the other. The job is the same, so it has one level:
     * the most frequent, and the highest if two are equally frequent. Null if no ad has one.
     */
    static Seniority level(List<AnalyzedPosting> ads) {
        Map<Seniority, Long> times = ads.stream().map(ad -> ad.analysis().getSeniority()).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(level -> level, Collectors.counting()));
        return times.entrySet().stream()
                .max(Map.Entry.<Seniority, Long>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).orElse(null);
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
