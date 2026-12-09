package com.simulathon.repository;

import com.simulathon.entity.PhaseShortlistDecision;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhaseShortlistDecisionRepository extends JpaRepository<PhaseShortlistDecision, UUID> {

    List<PhaseShortlistDecision> findByTeamIdOrderByDecidedAtDesc(UUID teamId);

    @EntityGraph(attributePaths = {"decidedByAdmin", "sourcePhase", "targetPhase"})
    List<PhaseShortlistDecision> findByTeamIdAndSourcePhaseIdOrderByDecidedAtAscCreatedAtAsc(
        UUID teamId,
        UUID sourcePhaseId
    );

    List<PhaseShortlistDecision> findBySourcePhaseIdOrderByDecidedAtDesc(UUID sourcePhaseId);

    @EntityGraph(attributePaths = {"team", "decidedByAdmin", "sourcePhase", "targetPhase"})
    List<PhaseShortlistDecision> findBySourcePhaseIdOrderByDecidedAtDescCreatedAtDesc(UUID sourcePhaseId);

    List<PhaseShortlistDecision> findByTeamPhaseStatusIdOrderByDecidedAtDesc(UUID teamPhaseStatusId);
}
