package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AnalysisRepository extends JpaRepository<Analysis, Long> {

    Optional<Analysis> findByJobPostingId(Long jobPostingId);

    /** Everything needed to show the analyses, in one query. The last one done comes first. */
    @Query("""
            select a from Analysis a
            join fetch a.jobPosting p join fetch p.company left join fetch a.origins
            where p.closedAt is null
            order by a.analyzedAt desc, a.id desc
            """)
    List<Analysis> findAllToShow();

    /** The open postings with an analysis, the last published first. Of the origins of the facts only the one of the relocation is read. */
    @Query("""
            select new io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting(
                p.id, a, p.analysisStatus, p.title, p.url, p.publishedAt, coalesce(c.lastSyncedAt, p.lastSeenAt),
                c.id, c.name, c.lastSyncedAt, c.failingSince, p.boardWorkMode, p.location, residence)
            from Analysis a join a.jobPosting p join p.company c
            left join a.origins residence on key(residence) = RESIDENCE
            where p.closedAt is null
            order by p.publishedAt desc, p.id desc
            """)
    List<AnalyzedPosting> findOpenPostings();

    /**
     * Another answer when an ad, its facts or a company changed, much faster than reading them. xmin is the number that PostgreSQL gives to
     * each change, always a new one: a row that is added or changed moves the sum, and one that is deleted moves the count too.
     */
    @Query(nativeQuery = true, value = """
            select concat_ws(' ',
                (select count(*) || '/' || coalesce(sum(cast(cast(xmin as text) as bigint)), 0) from analysis),
                (select count(*) || '/' || coalesce(sum(cast(cast(xmin as text) as bigint)), 0) from job_posting),
                (select count(*) || '/' || coalesce(sum(cast(cast(xmin as text) as bigint)), 0) from company))
            """)
    String version();

    /** One posting with everything to show on its page, closed or not. Empty if it was never analyzed. */
    @Query("""
            select a from Analysis a
            join fetch a.jobPosting p join fetch p.company left join fetch a.origins
            where p.id = :postingId
            """)
    Optional<Analysis> findToShow(Long postingId);
}
