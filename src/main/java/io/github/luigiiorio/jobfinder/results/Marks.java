package io.github.luigiiorio.jobfinder.results;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobStatus;

/** What a visitor marked, ready for the pages. */
class Marks {

    /** One marked job. */
    record MarkedJob(Long id, SavedJobStatus status, String title, String company, String url, boolean closed, String markedOn) {
    }

    /** Without a login. */
    static final Marks NONE = new Marks(List.of(), Map.of());

    private final List<MarkedJob> jobs;
    private final Map<Long, MarkedJob> byId = new HashMap<>();
    private final Map<String, MarkedJob> applications = new HashMap<>();

    /**
     * @param jobs  the last marked first
     * @param names the same jobs by number, to compare them with the others
     */
    Marks(List<MarkedJob> jobs, Map<Long, PostingName> names) {
        this.jobs = List.copyOf(jobs);
        for (MarkedJob job : jobs) {
            byId.put(job.id(), job);
            if (job.status().isApplication()) {
                applications.putIfAbsent(names.get(job.id()).sameJob(), job);
            }
        }
    }

    /** Null if it is not marked. */
    MarkedJob of(Long postingId) {
        return byId.get(postingId);
    }

    /** The last application for a job with the same title in the same company, null if there is none. Not for a marked job. */
    MarkedJob similarApplication(PostingName posting) {
        return byId.containsKey(posting.id()) ? null : applications.get(posting.sameJob());
    }

    List<MarkedJob> with(SavedJobStatus status) {
        return jobs.stream().filter(job -> job.status() == status).toList();
    }
}
