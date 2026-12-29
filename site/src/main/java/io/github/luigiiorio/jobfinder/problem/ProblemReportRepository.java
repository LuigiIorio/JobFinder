package io.github.luigiiorio.jobfinder.problem;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ProblemReportRepository extends JpaRepository<ProblemReport, Long> {

    long countByReportedAtAfter(Instant limit);

    /** Until the end of the transaction the other reports wait: two equal ones at the same moment would not see each other. */
    @Query(nativeQuery = true, value = "select 1 from (select pg_advisory_xact_lock(hashtext('problem_report'))) as waited")
    int oneAtATime();

    /** The same text from the same page and with the same email, even without them. */
    @Query("""
            select count(r) > 0 from ProblemReport r
            where r.message = :message and r.email is not distinct from :email and r.page is not distinct from :page and r.reportedAt > :limit
            """)
    boolean isThere(String message, String email, String page, Instant limit);

    List<ProblemReport> findAllByOrderByReportedAtDesc();

    @Modifying
    @Query("delete from ProblemReport r where r.reportedAt < :limit")
    int deleteReportedBefore(Instant limit);
}
