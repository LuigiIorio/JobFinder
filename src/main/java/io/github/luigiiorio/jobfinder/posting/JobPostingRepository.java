package io.github.luigiiorio.jobfinder.posting;

import java.util.List;

import io.github.luigiiorio.jobfinder.company.Company;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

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

    /** Open postings that Claude still has to read, newest first. Only the ids: the texts are long. */
    @Query("""
            select p.id from JobPosting p
            where p.closedAt is null and p.analysisStatus = AnalysisStatus.WAITING
            order by p.publishedAt desc, p.id desc
            """)
    List<Long> findIdsToAnalyze(Limit limit);

    /** How many open postings have this status. */
    long countByClosedAtIsNullAndAnalysisStatus(AnalysisStatus analysisStatus);
}
