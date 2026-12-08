package com.simulathon.repository;

import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompetitionPhaseRepository extends JpaRepository<CompetitionPhase, UUID> {

    Optional<CompetitionPhase> findByPhaseCode(PhaseCode phaseCode);

    boolean existsByPhaseCode(PhaseCode phaseCode);

    List<CompetitionPhase> findAllByOrderByDisplayOrderAsc();

    List<CompetitionPhase> findAllByEnabledTrueOrderByDisplayOrderAsc();

    List<CompetitionPhase> findByStatusOrderByDisplayOrderAsc(PhaseStatus status);
}
