package io.github.luigiiorio.jobfinder.analysis;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface QualityPostingRepository extends JpaRepository<QualityPosting, Long> {

    List<QualityPosting> findAllByOrderById();
}
