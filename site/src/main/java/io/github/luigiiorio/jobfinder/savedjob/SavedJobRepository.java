package io.github.luigiiorio.jobfinder.savedjob;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface SavedJobRepository extends JpaRepository<SavedJob, Long> {

    List<SavedJob> findByAccountIdOrderBySavedAtDescIdDesc(Long accountId);

    /**
     * Until the end of the transaction, the other clicks of the same account wait: two of them on the same jobs would stop each other.
     * Empty if the account was deleted in the meantime.
     */
    @Query(nativeQuery = true, value = "select id from account where id = :accountId for update")
    Optional<Long> oneAtATime(Long accountId);

    /**
     * One command, so two clicks at the same time cannot make two rows. The same state again keeps its first date, and
     * hiding never replaces an application: its date would be lost.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into saved_job (account_id, job_posting_id, status, saved_at)
            values (:accountId, :jobPostingId, :status, :now)
            on conflict (account_id, job_posting_id) do update
            set status = excluded.status, saved_at = excluded.saved_at
            where excluded.status <> 'HIDDEN' and saved_job.status <> excluded.status
            """)
    void mark(Long accountId, Long jobPostingId, String status, Instant now);

    @Modifying
    @Query("delete from SavedJob s where s.accountId = :accountId and s.jobPostingId = :jobPostingId")
    void unmark(Long accountId, Long jobPostingId);

    @Modifying
    @Query("delete from SavedJob s where s.accountId = :accountId and s.jobPostingId in :jobPostingIds and s.status = HIDDEN")
    void unhide(Long accountId, List<Long> jobPostingIds);
}
