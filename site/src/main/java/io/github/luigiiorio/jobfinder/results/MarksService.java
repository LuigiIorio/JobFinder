package io.github.luigiiorio.jobfinder.results;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.luigiiorio.jobfinder.account.LoggedInAccount;
import io.github.luigiiorio.jobfinder.results.Marks.MarkedJob;
import io.github.luigiiorio.jobfinder.results.PostingNames.PostingName;
import io.github.luigiiorio.jobfinder.savedjob.SavedJob;
import io.github.luigiiorio.jobfinder.savedjob.SavedJobService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Puts together the marks of a user, which are only numbers, and the titles of the ads. */
@Service
class MarksService {

    private final SavedJobService savedJobs;
    private final PostingNames postingNames;
    private final ZoneId zone;

    MarksService(SavedJobService savedJobs, PostingNames postingNames, @Value("${jobfinder.sync.zone}") String zone) {
        this.savedJobs = savedJobs;
        this.postingNames = postingNames;
        this.zone = ZoneId.of(zone);
    }

    /** @param account null without a login */
    Marks of(LoggedInAccount account) {
        List<SavedJob> saved = account == null ? List.of() : savedJobs.of(account.id());
        if (saved.isEmpty()) {
            return Marks.NONE;
        }
        Map<Long, PostingName> names = postingNames.findNames(saved.stream().map(SavedJob::getJobPostingId).toList()).stream()
                .collect(Collectors.toMap(PostingName::id, Function.identity()));
        // No foreign key: if an ad is gone, its mark is just not shown
        return new Marks(saved.stream().filter(job -> names.containsKey(job.getJobPostingId()))
                .map(job -> marked(job, names.get(job.getJobPostingId()))).toList(), names);
    }

    private MarkedJob marked(SavedJob job, PostingName name) {
        return new MarkedJob(name.id(), job.getStatus(), CleanTitle.of(name.title()), name.company(), name.url(), name.closedAt() != null,
                JobCard.DATE.format(job.getSavedAt().atZone(zone)));
    }

    /** The ones that do not exist are left out. */
    List<PostingName> names(List<Long> postingIds) {
        return postingNames.findNames(postingIds);
    }
}
