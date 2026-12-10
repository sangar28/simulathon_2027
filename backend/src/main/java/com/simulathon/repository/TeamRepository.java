package com.simulathon.repository;

import com.simulathon.entity.Team;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeamRepository extends JpaRepository<Team, UUID> {

    Optional<Team> findByTeamRegistrationId(String teamRegistrationId);

    boolean existsByTeamRegistrationId(String teamRegistrationId);

    boolean existsByTeamNameIgnoreCase(String teamName);

    List<Team> findAllByOrderByTeamRegistrationIdAsc();

    List<Team> findByIdIn(Collection<UUID> ids);

    @Query("""
        SELECT
            COUNT(t),
            SUM(CASE WHEN sub.id IS NOT NULL AND sub.status IN (
                com.simulathon.entity.PhaseSubmissionStatus.SUBMITTED,
                com.simulathon.entity.PhaseSubmissionStatus.UNDER_REVIEW,
                com.simulathon.entity.PhaseSubmissionStatus.EVALUATED
            ) THEN 1 ELSE 0 END),
            SUM(CASE WHEN sub.id IS NOT NULL AND sub.status = com.simulathon.entity.PhaseSubmissionStatus.DRAFT THEN 1 ELSE 0 END),
            SUM(CASE WHEN sub.id IS NULL THEN 1 ELSE 0 END),
            SUM(CASE WHEN sub.id IS NOT NULL AND sub.evaluationFinalized = TRUE THEN 1 ELSE 0 END),
            SUM(CASE WHEN (
                (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                    com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                    com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                ))
            ) THEN 1 ELSE 0 END),
            SUM(CASE WHEN NOT (
                (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                    com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                    com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                ))
            ) AND r2.id IS NOT NULL AND r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED THEN 1 ELSE 0 END)
        FROM Team t
        LEFT JOIN TeamPhaseStatus r1 ON r1.team = t AND r1.phase.id = :round1PhaseId
        LEFT JOIN TeamPhaseStatus r2 ON r2.team = t AND r2.phase.id = :round2PhaseId
        LEFT JOIN TeamPhaseStatus r3 ON r3.team = t AND r3.phase.id = :round3PhaseId
        LEFT JOIN PhaseSubmission sub ON sub.team = t AND sub.phase.id = :round2PhaseId
        WHERE (
            (r1.id IS NOT NULL
                AND (r1.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED OR r1.shortlistedForNextRound = TRUE)
                AND (r2.id IS NULL OR r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE))
            OR
            (r1.id IS NULL
                AND r2.id IS NOT NULL
                AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE
                AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED)
        )
        """)
    List<Object[]> findRound2SummaryStats(
        @Param("round1PhaseId") UUID round1PhaseId,
        @Param("round2PhaseId") UUID round2PhaseId,
        @Param("round3PhaseId") UUID round3PhaseId
    );

    @Query("""
        SELECT DISTINCT t.collegeName
        FROM Team t
        LEFT JOIN TeamPhaseStatus r1 ON r1.team = t AND r1.phase.id = :round1PhaseId
        LEFT JOIN TeamPhaseStatus r2 ON r2.team = t AND r2.phase.id = :round2PhaseId
        WHERE t.collegeName IS NOT NULL
          AND TRIM(t.collegeName) <> ''
          AND (
              (r1.id IS NOT NULL
                  AND (r1.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED OR r1.shortlistedForNextRound = TRUE)
                  AND (r2.id IS NULL OR r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE))
              OR
              (r1.id IS NULL
                  AND r2.id IS NOT NULL
                  AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE
                  AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED)
          )
        ORDER BY t.collegeName ASC
        """)
    List<String> findRound2AvailableColleges(
        @Param("round1PhaseId") UUID round1PhaseId,
        @Param("round2PhaseId") UUID round2PhaseId
    );

    @Query(
        value = """
            SELECT t.id
            FROM Team t
            LEFT JOIN TeamPhaseStatus r1 ON r1.team = t AND r1.phase.id = :round1PhaseId
            LEFT JOIN TeamPhaseStatus r2 ON r2.team = t AND r2.phase.id = :round2PhaseId
            LEFT JOIN TeamPhaseStatus r3 ON r3.team = t AND r3.phase.id = :round3PhaseId
            LEFT JOIN PhaseSubmission sub ON sub.team = t AND sub.phase.id = :round2PhaseId
            LEFT JOIN Participant leader ON leader.team = t AND leader.role = com.simulathon.entity.ParticipantRole.LEADER
            WHERE (
                (r1.id IS NOT NULL
                    AND (r1.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED OR r1.shortlistedForNextRound = TRUE)
                    AND (r2.id IS NULL OR r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE))
                OR
                (r1.id IS NULL
                    AND r2.id IS NOT NULL
                    AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE
                    AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED)
            )
            AND (
                :search = ''
                OR LOWER(t.teamName) LIKE CONCAT('%', LOWER(:search), '%')
                OR LOWER(t.teamRegistrationId) LIKE CONCAT('%', LOWER(:search), '%')
                OR (leader.id IS NOT NULL AND LOWER(leader.fullName) LIKE CONCAT('%', LOWER(:search), '%'))
            )
            AND (
                :college = ''
                OR LOWER(t.collegeName) = LOWER(:college)
            )
            AND (
                :submissionStatus = ''
                OR :submissionStatus = 'ALL'
                OR (:submissionStatus = 'NOT_STARTED' AND sub.id IS NULL)
                OR (sub.id IS NOT NULL AND CAST(sub.status AS string) = :submissionStatus)
            )
            AND (
                :shortlistStatus = ''
                OR :shortlistStatus = 'ALL'
                OR (:shortlistStatus = 'SHORTLISTED' AND (
                    (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                    OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                        com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                        com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                    ))
                ))
                OR (:shortlistStatus = 'REJECTED'
                    AND NOT (
                        (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                        OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                            com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                            com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                        ))
                    )
                    AND r2.id IS NOT NULL
                    AND r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED)
                OR (:shortlistStatus = 'PENDING_REVIEW'
                    AND NOT (
                        (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                        OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                            com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                            com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                        ))
                    )
                    AND (r2.id IS NULL OR r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED))
            )
            ORDER BY CASE WHEN sub.submittedAt IS NULL THEN 1 ELSE 0 END ASC, sub.submittedAt ASC, t.teamRegistrationId ASC
            """,
        countQuery = """
            SELECT COUNT(t.id)
            FROM Team t
            LEFT JOIN TeamPhaseStatus r1 ON r1.team = t AND r1.phase.id = :round1PhaseId
            LEFT JOIN TeamPhaseStatus r2 ON r2.team = t AND r2.phase.id = :round2PhaseId
            LEFT JOIN TeamPhaseStatus r3 ON r3.team = t AND r3.phase.id = :round3PhaseId
            LEFT JOIN PhaseSubmission sub ON sub.team = t AND sub.phase.id = :round2PhaseId
            LEFT JOIN Participant leader ON leader.team = t AND leader.role = com.simulathon.entity.ParticipantRole.LEADER
            WHERE (
                (r1.id IS NOT NULL
                    AND (r1.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED OR r1.shortlistedForNextRound = TRUE)
                    AND (r2.id IS NULL OR r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE))
                OR
                (r1.id IS NULL
                    AND r2.id IS NOT NULL
                    AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE
                    AND r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED)
            )
            AND (
                :search = ''
                OR LOWER(t.teamName) LIKE CONCAT('%', LOWER(:search), '%')
                OR LOWER(t.teamRegistrationId) LIKE CONCAT('%', LOWER(:search), '%')
                OR (leader.id IS NOT NULL AND LOWER(leader.fullName) LIKE CONCAT('%', LOWER(:search), '%'))
            )
            AND (
                :college = ''
                OR LOWER(t.collegeName) = LOWER(:college)
            )
            AND (
                :submissionStatus = ''
                OR :submissionStatus = 'ALL'
                OR (:submissionStatus = 'NOT_STARTED' AND sub.id IS NULL)
                OR (sub.id IS NOT NULL AND CAST(sub.status AS string) = :submissionStatus)
            )
            AND (
                :shortlistStatus = ''
                OR :shortlistStatus = 'ALL'
                OR (:shortlistStatus = 'SHORTLISTED' AND (
                    (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                    OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                        com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                        com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                    ))
                ))
                OR (:shortlistStatus = 'REJECTED'
                    AND NOT (
                        (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                        OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                            com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                            com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                        ))
                    )
                    AND r2.id IS NOT NULL
                    AND r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED)
                OR (:shortlistStatus = 'PENDING_REVIEW'
                    AND NOT (
                        (r2.id IS NOT NULL AND (r2.shortlistedForNextRound = TRUE OR r2.eligibilityStatus = com.simulathon.entity.TeamPhaseEligibilityStatus.SHORTLISTED))
                        OR (r3.id IS NOT NULL AND r3.eligibilityStatus NOT IN (
                            com.simulathon.entity.TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                            com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED
                        ))
                    )
                    AND (r2.id IS NULL OR r2.eligibilityStatus <> com.simulathon.entity.TeamPhaseEligibilityStatus.REJECTED))
            )
            """
    )
    Page<UUID> findEligibleRound2TeamIdsPage(
        @Param("round1PhaseId") UUID round1PhaseId,
        @Param("round2PhaseId") UUID round2PhaseId,
        @Param("round3PhaseId") UUID round3PhaseId,
        @Param("search") String search,
        @Param("college") String college,
        @Param("submissionStatus") String submissionStatus,
        @Param("shortlistStatus") String shortlistStatus,
        Pageable pageable
    );
}
