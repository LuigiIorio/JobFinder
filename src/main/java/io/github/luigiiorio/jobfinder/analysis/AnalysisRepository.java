package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

import io.github.luigiiorio.jobfinder.posting.AnalysisStatus;
import io.github.luigiiorio.jobfinder.posting.JobPosting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AnalysisRepository extends JpaRepository<Analysis, Long> {

    Optional<Analysis> findByJobPosting(JobPosting jobPosting);

    /** Everything needed to show the analyses, in one query. The last one done comes first. */
    @Query("""
            select a from Analysis a
            join fetch a.jobPosting p join fetch p.company left join fetch a.origins
            where p.closedAt is null
            order by a.analyzedAt desc, a.id desc
            """)
    List<Analysis> findAllToShow();

    /** The last analysis of exactly this text (title, place and description) by this model with these instructions, whatever the posting. */
    Optional<Analysis> findFirstByAnalyzedContentHashAndModelAndInstructionsHashOrderByAnalyzedAtDesc(
            String contentHash, String model, String instructionsHash);

    /** The open postings to read again, the newest first. The ones with a new text are not here: they are already waiting. */
    @Query("""
            select p.id from Analysis a join a.jobPosting p
            where p.closedAt is null and p.analysisStatus = AnalysisStatus.DONE
              and (a.instructionsHash is null or a.instructionsHash <> :today)
            order by p.publishedAt desc, p.id desc
            """)
    List<Long> findReadWithOtherInstructions(String today);

    /** The open postings with an analysis, the last published first. The origins of the facts are not read. */
    @Query("""
            select new io.github.luigiiorio.jobfinder.analysis.AnalyzedPosting(
                p.id, a, p.analysisStatus, p.title, p.url, p.publishedAt, p.firstSeenAt, p.lastSeenAt,
                c.name, c.firstSyncedAt, c.lastSyncedAt, c.failingSince, p.boardWorkMode)
            from Analysis a join a.jobPosting p join p.company c
            where p.closedAt is null
            order by p.publishedAt desc, p.id desc
            """)
    List<AnalyzedPosting> findOpenPostings();

    /** One posting with everything to show on its page, closed or not. Empty if it was never analyzed. */
    @Query("""
            select a from Analysis a
            join fetch a.jobPosting p join fetch p.company left join fetch a.origins
            where p.id = :postingId
            """)
    Optional<Analysis> findToShow(Long postingId);

    /** Open postings with this status and no facts at all, not even about an older text. */
    @Query("""
            select count(p) from JobPosting p
            where p.closedAt is null and p.analysisStatus = :status
              and not exists (select 1 from Analysis a where a.jobPosting = p)
            """)
    long countNeverAnalyzed(AnalysisStatus status);
}
