package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;
import java.util.Optional;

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
}
