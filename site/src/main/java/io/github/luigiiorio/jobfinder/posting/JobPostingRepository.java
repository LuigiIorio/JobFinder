package io.github.luigiiorio.jobfinder.posting;


import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    /**
     * Until the end of the transaction, whoever changes the same posting waits. The posting can be missing, so there may be no
     * row to lock: without this, an ad and the answer about it, arriving together, would not see each other.
     */
    @Query(nativeQuery = true, value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:id)) AS turn")
    int oneAtATime(Long id);
}
