package io.github.luigiiorio.jobfinder.analysis;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ModelReadingRepository extends JpaRepository<ModelReading, Long> {

    boolean existsByJobPostingIdAndModelAndContentHash(Long jobPostingId, String model, String contentHash);
}
