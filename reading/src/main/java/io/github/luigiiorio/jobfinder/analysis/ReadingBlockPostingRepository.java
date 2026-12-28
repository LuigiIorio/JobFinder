package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReadingBlockPostingRepository extends JpaRepository<ReadingBlockPosting, Long> {

    List<ReadingBlockPosting> findByBlockNumberOrderById(int blockNumber);

    ReadingBlockPosting findByBlockNumberAndJobPostingId(int blockNumber, Long jobPostingId);
}
