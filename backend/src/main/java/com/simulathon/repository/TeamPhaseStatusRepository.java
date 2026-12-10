package com.simulathon.repository;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamPhaseStatusRepository extends JpaRepository<TeamPhaseStatus, UUID> {

    Optional<TeamPhaseStatus> findByTeamIdAndPhaseId(UUID teamId, UUID phaseId);

    Optional<TeamPhaseStatus> findByTeamIdAndPhasePhaseCode(UUID teamId, PhaseCode phaseCode);

    @EntityGraph(attributePaths = {"team", "phase"})
    List<TeamPhaseStatus> findAllByOrderByPhaseDisplayOrderAsc();

    @EntityGraph(attributePaths = "phase")
    List<TeamPhaseStatus> findByTeamIdOrderByPhaseDisplayOrderAsc(UUID teamId);

    @EntityGraph(attributePaths = "team")
    List<TeamPhaseStatus> findByPhaseId(UUID phaseId);

    @EntityGraph(attributePaths = "team")
    List<TeamPhaseStatus> findByPhaseIdAndTeamIdIn(UUID phaseId, Collection<UUID> teamIds);

    @EntityGraph(attributePaths = "team")
    List<TeamPhaseStatus> findByPhaseIdAndEligibilityStatusOrderByUpdatedAtDesc(
        UUID phaseId,
        TeamPhaseEligibilityStatus eligibilityStatus
    );

    @EntityGraph(attributePaths = "team")
    List<TeamPhaseStatus> findByPhasePhaseCodeAndShortlistedForNextRoundTrueOrderByDecidedAtAsc(PhaseCode phaseCode);
}
