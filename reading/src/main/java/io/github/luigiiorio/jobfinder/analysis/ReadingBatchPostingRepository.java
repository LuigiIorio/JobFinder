package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReadingBatchPostingRepository extends JpaRepository<ReadingBatchPosting, Long> {

    List<ReadingBatchPosting> findByBatchIdOrderById(Long batchId);

    int countByBatchIdAndOutcomeIsNull(Long batchId);
}
