package io.github.luigiiorio.jobfinder.results;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.filter.FilterName;
import io.github.luigiiorio.jobfinder.filter.FilterResult;

/**
 * The jobs hidden only because the ad does not say something that a strict filter asks for. They would come back in weak
 * mode, so the jobs that another filter rejects are not here.
 *
 * @param byFilter how many for each filter. A job that misses two facts is in both, and once in the total
 */
record HiddenJobs(long total, Map<FilterName, Long> byFilter) {

    /** @param postings the results of the filters, one list for each job with no ad that passes */
    static HiddenJobs of(List<List<FilterResult>> postings) {
        long total = 0;
        Map<FilterName, Long> byFilter = new EnumMap<>(FilterName.class);
        for (List<FilterResult> results : postings) {
            if (saysTheOpposite(results)) {
                continue;
            }
            total++;
            results.stream().filter(FilterResult::hiddenBecauseNotStated)
                    .forEach(result -> byFilter.merge(result.filter(), 1L, Long::sum));
        }
        return new HiddenJobs(total, byFilter);
    }

    /** The ad of a job that is the nearest to pass: one that only does not say something, if there is one. */
    static List<FilterResult> closest(List<List<FilterResult>> adsOfOneJob) {
        return adsOfOneJob.stream().filter(results -> !saysTheOpposite(results)).findFirst().orElseGet(adsOfOneJob::getFirst);
    }

    private static boolean saysTheOpposite(List<FilterResult> results) {
        return results.stream().anyMatch(result -> result.answer() == FilterResult.Answer.NO);
    }
}
