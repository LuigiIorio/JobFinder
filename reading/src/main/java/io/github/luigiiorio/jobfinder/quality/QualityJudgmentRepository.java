package io.github.luigiiorio.jobfinder.quality;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface QualityJudgmentRepository extends JpaRepository<QualityJudgment, Long> {

    List<QualityJudgment> findByQualityPostingId(Long qualityPostingId);

    Optional<QualityJudgment> findByQualityPostingIdAndFact(Long qualityPostingId, JudgedFact fact);
}
