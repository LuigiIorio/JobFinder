package io.github.luigiiorio.jobfinder.posting;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    /**
     * Open postings of all companies, newest first. Reads only the columns to show, not the long descriptions.
     * They were all on the job board at the last sync of their company.
     */
    @Query("""
            select new io.github.luigiiorio.jobfinder.posting.OpenJob(
                c.name, p.title, p.location, p.url, p.publishedAt, coalesce(c.lastSyncedAt, p.lastSeenAt))
            from JobPosting p join p.company c
            where p.closedAt is null
            order by p.publishedAt desc, p.id desc
            """)
    List<OpenJob> findOpenJobs();

    /**
     * Until the end of the transaction, whoever changes the same posting waits. The posting can be missing, so there may be no
     * row to lock: without this, an ad and the answer about it, arriving together, would not see each other.
     */
    @Query(nativeQuery = true, value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:id)) AS turn")
    int oneAtATime(Long id);
}
