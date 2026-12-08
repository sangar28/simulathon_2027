package com.simulathon.repository;

import com.simulathon.entity.PhaseSubmission;
import com.simulathon.entity.PhaseSubmissionStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhaseSubmissionRepository extends JpaRepository<PhaseSubmission, UUID> {

    Optional<PhaseSubmission> findByPhaseIdAndTeamId(UUID phaseId, UUID teamId);

    List<PhaseSubmission> findByTeamIdOrderByUpdatedAtDesc(UUID teamId);

    List<PhaseSubmission> findByPhaseIdAndStatusOrderBySubmittedAtAsc(UUID phaseId, PhaseSubmissionStatus status);
}
