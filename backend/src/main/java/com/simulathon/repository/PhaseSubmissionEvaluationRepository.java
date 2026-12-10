package com.simulathon.repository;

import com.simulathon.entity.EvaluationStatus;
import com.simulathon.entity.PhaseSubmissionEvaluation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhaseSubmissionEvaluationRepository extends JpaRepository<PhaseSubmissionEvaluation, UUID> {

    @EntityGraph(attributePaths = {"criteriaVersion", "evaluatedByAdmin"})
    List<PhaseSubmissionEvaluation> findBySubmissionIdOrderByCreatedAtDesc(UUID submissionId);

    @EntityGraph(attributePaths = {"criteriaVersion", "evaluatedByAdmin"})
    Optional<PhaseSubmissionEvaluation> findFirstBySubmissionIdAndEvaluationStatusOrderByUpdatedAtDesc(
        UUID submissionId,
        EvaluationStatus evaluationStatus
    );

    @EntityGraph(attributePaths = {"criteriaVersion", "evaluatedByAdmin"})
    Optional<PhaseSubmissionEvaluation> findFirstBySubmissionIdOrderByCreatedAtDesc(UUID submissionId);
}
