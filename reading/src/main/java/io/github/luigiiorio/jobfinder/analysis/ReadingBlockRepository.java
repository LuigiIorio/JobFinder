package io.github.luigiiorio.jobfinder.analysis;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReadingBlockRepository extends JpaRepository<ReadingBlock, Integer> {

    long countByApprovedAtIsNotNull();

    /** The block that is being read. */
    Optional<ReadingBlock> findFirstByFinishedAtIsNullAndStoppedIsNullOrderByNumber();
}
