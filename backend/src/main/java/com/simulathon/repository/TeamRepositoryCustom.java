package com.simulathon.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Programmatic JPA Criteria API queries for Round 2 eligible team summaries,
 * college filter lists, and paginated directory lookups.
 */
public interface TeamRepositoryCustom {

    List<Object[]> findRound2SummaryStats(UUID round1PhaseId, UUID round2PhaseId, UUID round3PhaseId);

    List<String> findRound2AvailableColleges(UUID round1PhaseId, UUID round2PhaseId);

    Page<UUID> findEligibleRound2TeamIdsPage(
        UUID round1PhaseId,
        UUID round2PhaseId,
        UUID round3PhaseId,
        String search,
        String college,
        String submissionStatus,
        String shortlistStatus,
        Pageable pageable
    );
}
