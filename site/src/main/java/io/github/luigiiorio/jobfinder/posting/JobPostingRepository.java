package io.github.luigiiorio.jobfinder.posting;

import java.util.List;

import io.github.luigiiorio.jobfinder.company.Company;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    /** All postings of a company, closed ones included, so a posting that comes back can be reopened. */
    List<JobPosting> findByCompany(Company company);

    /** Open postings of all companies, newest first. Reads only the columns to show, not the long descriptions. */
    @Query("""
            select new io.github.luigiiorio.jobfinder.posting.OpenJob(
                c.name, p.title, p.location, p.url, p.publishedAt, p.lastSeenAt)
            from JobPosting p join p.company c
            where p.closedAt is null
            order by p.publishedAt desc, p.id desc
            """)
    List<OpenJob> findOpenJobs();

    /** Open postings never sent, and all the ones that are not as they were sent. The version is the one of PostingMessage. */
    @Query("""
            select p.id from JobPosting p
            where (p.sentVersion is null and p.closedAt is null)
               or p.sentVersion <> concat(p.contentHash, case when p.closedAt is null then '' else ' closed' end)
            order by p.id
            """)
    List<Long> findToSend();

    @Query("select p from JobPosting p join fetch p.company where p.id = :id")
    JobPosting findWithCompany(Long id);

    @Transactional
    @Modifying
    @Query("update JobPosting p set p.sentVersion = :version where p.id = :id")
    void markSent(Long id, String version);

    /** Only if the posting still has this text. */
    @Transactional
    @Modifying
    @Query("""
            update JobPosting p set p.analysisStatus = :status, p.analysisAttempts = :attempts, p.analysisError = :error
            where p.id = :id and p.contentHash = :contentHash
            """)
    void updateAnalysisStatus(Long id, String contentHash, AnalysisStatus status, int attempts, String error);

    /** How many open postings have this status. */
    long countByClosedAtIsNullAndAnalysisStatus(AnalysisStatus analysisStatus);
}
