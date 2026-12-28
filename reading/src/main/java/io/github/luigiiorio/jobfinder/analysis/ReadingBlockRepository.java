package io.github.luigiiorio.jobfinder.analysis;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReadingBlockRepository extends JpaRepository<ReadingBlock, Integer> {

    long countByApprovedAtIsNotNull();
}
