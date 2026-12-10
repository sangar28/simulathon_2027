package com.simulathon.repository;

import com.simulathon.entity.PhaseSubmission;
import com.simulathon.entity.PhaseSubmissionStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PhaseSubmissionRepository extends JpaRepository<PhaseSubmission, UUID> {

    Optional<PhaseSubmission> findByPhaseIdAndTeamId(UUID phaseId, UUID teamId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM PhaseSubmission s WHERE s.phase.id = :phaseId AND s.team.id = :teamId")
    Optional<PhaseSubmission> findByPhaseIdAndTeamIdForUpdate(
        @Param("phaseId") UUID phaseId,
        @Param("teamId") UUID teamId
    );

    @EntityGraph(attributePaths = {"team", "submittedByParticipant", "lastModifiedByParticipant", "evaluatedByAdmin"})
    List<PhaseSubmission> findByPhaseIdOrderByUpdatedAtDesc(UUID phaseId);

    @EntityGraph(attributePaths = {"team", "submittedByParticipant", "lastModifiedByParticipant", "evaluatedByAdmin"})
    List<PhaseSubmission> findByPhaseIdAndTeamIdIn(UUID phaseId, Collection<UUID> teamIds);

    List<PhaseSubmission> findByTeamIdOrderByUpdatedAtDesc(UUID teamId);

    List<PhaseSubmission> findByPhaseIdAndStatusOrderBySubmittedAtAsc(UUID phaseId, PhaseSubmissionStatus status);
}
