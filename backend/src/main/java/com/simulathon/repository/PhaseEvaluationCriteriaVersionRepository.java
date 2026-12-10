package com.simulathon.repository;

import com.simulathon.entity.PhaseEvaluationCriteriaVersion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PhaseEvaluationCriteriaVersionRepository extends JpaRepository<PhaseEvaluationCriteriaVersion, UUID> {

    Optional<PhaseEvaluationCriteriaVersion> findFirstByPhaseIdAndActiveTrueOrderByVersionNumberDesc(UUID phaseId);

    Optional<PhaseEvaluationCriteriaVersion> findByPhaseIdAndVersionNumber(UUID phaseId, int versionNumber);

    List<PhaseEvaluationCriteriaVersion> findByPhaseIdOrderByVersionNumberDesc(UUID phaseId);

    @Query("SELECT COALESCE(MAX(v.versionNumber), 0) FROM PhaseEvaluationCriteriaVersion v WHERE v.phase.id = :phaseId")
    int findMaxVersionNumberByPhaseId(@Param("phaseId") UUID phaseId);
}
