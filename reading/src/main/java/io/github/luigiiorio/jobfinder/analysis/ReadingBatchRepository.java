package io.github.luigiiorio.jobfinder.analysis;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReadingBatchRepository extends JpaRepository<ReadingBatch, Long> {

    /** The batch that is out: there is never more than one. */
    Optional<ReadingBatch> findByFinishedAtIsNull();

    boolean existsByFinishedAtIsNull();

    boolean existsByClaudeId(String claudeId);

    Optional<ReadingBatch> findFirstByPurposeAndFinishedAtIsNotNullOrderByIdDesc(ReadingBatch.Purpose purpose);
}
