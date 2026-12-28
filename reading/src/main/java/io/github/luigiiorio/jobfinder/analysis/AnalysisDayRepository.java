package io.github.luigiiorio.jobfinder.analysis;

import java.time.LocalDate;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalysisDayRepository extends JpaRepository<AnalysisDay, LocalDate> {
}
