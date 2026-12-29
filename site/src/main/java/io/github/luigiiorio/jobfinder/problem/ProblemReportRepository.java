package io.github.luigiiorio.jobfinder.problem;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ProblemReportRepository extends JpaRepository<ProblemReport, Long> {

    long countByReportedAtAfter(Instant limit);

    List<ProblemReport> findAllByOrderByReportedAtDesc();

    @Modifying
    @Query("delete from ProblemReport r where r.reportedAt < :limit")
    int deleteReportedBefore(Instant limit);
}
