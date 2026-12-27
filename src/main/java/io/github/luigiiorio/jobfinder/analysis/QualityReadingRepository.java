package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QualityReadingRepository extends JpaRepository<QualityReading, Long> {

    List<QualityReading> findByModelAndInstructionsHash(String model, String instructionsHash);
}
