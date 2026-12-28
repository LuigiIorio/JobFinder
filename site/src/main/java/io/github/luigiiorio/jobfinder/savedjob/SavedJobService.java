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

    @Transactional
    public void mark(Long accountId, List<Long> postingIds, SavedJobStatus status, Instant now) {
        postingIds.forEach(id -> repository.mark(accountId, id, status.name(), now));
    }

    @Transactional
    public void unmark(Long accountId, Long postingId) {
        repository.unmark(accountId, postingId);
    }

    /** Leaves the applications as they are. */
    @Transactional
    public void unhide(Long accountId, List<Long> postingIds) {
        repository.unhide(accountId, postingIds);
    }
}
