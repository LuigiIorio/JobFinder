package io.github.luigiiorio.jobfinder.savedjob;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The jobs that each user marked as applied or hidden. */
@Service
public class SavedJobService {

    private final SavedJobRepository repository;

    SavedJobService(SavedJobRepository repository) {
        this.repository = repository;
    }

    /** The last marked first. */
    @Transactional(readOnly = true)
    public List<SavedJob> of(Long accountId) {
        return repository.findByAccountIdOrderBySavedAtDescIdDesc(accountId);
    }

    /** Nothing happens if the account was deleted a moment ago. */
    @Transactional
    public void mark(Long accountId, List<Long> postingIds, SavedJobStatus status, Instant now) {
        if (repository.oneAtATime(accountId).isPresent()) {
            postingIds.forEach(id -> repository.mark(accountId, id, status.name(), now));
        }
    }

    @Transactional
    public void unmark(Long accountId, Long postingId) {
        repository.oneAtATime(accountId);
        repository.unmark(accountId, postingId);
    }

    /** Leaves the applications as they are. */
    @Transactional
    public void unhide(Long accountId, List<Long> postingIds) {
        repository.oneAtATime(accountId);
        repository.unhide(accountId, postingIds);
    }
}
