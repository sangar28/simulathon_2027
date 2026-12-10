package com.simulathon.repository;

import com.simulathon.entity.PhaseSubmissionPolicy;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhaseSubmissionPolicyRepository extends JpaRepository<PhaseSubmissionPolicy, UUID> {

    Optional<PhaseSubmissionPolicy> findByPhaseId(UUID phaseId);
}
