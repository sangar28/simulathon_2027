package com.simulathon.repository;

import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseSubmission;
import com.simulathon.entity.PhaseSubmissionStatus;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.hibernate.query.criteria.JpaEntityJoin;
import org.hibernate.query.criteria.JpaRoot;
import org.hibernate.query.sqm.tree.SqmJoinType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/**
 * Criteria API implementation of {@link TeamRepositoryCustom}.
 * Uses {@link EntityManager} and {@link CriteriaBuilder} directly instead of complex
 * multi-level JPQL {@code @Query} strings so Hibernate never runs heavy ANTLR4 ATN closure
 * expansion during repository initialization.
 */
public class TeamRepositoryImpl implements TeamRepositoryCustom {

    private static final UUID MISSING_PHASE_SENTINEL = new UUID(0L, 0L);

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<Object[]> findRound2SummaryStats(UUID round1PhaseId, UUID round2PhaseId, UUID round3PhaseId) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);

        Round2QueryContext ctx = buildQueryContext(
            cb,
            cq,
            round1PhaseId,
            round2PhaseId,
            round3PhaseId,
            true,
            true,
            false
        );

        Predicate isSubmittedFamily = cb.and(
            cb.isNotNull(ctx.submission().get("id")),
            ctx.submission().get("status").in(
                PhaseSubmissionStatus.SUBMITTED,
                PhaseSubmissionStatus.UNDER_REVIEW,
                PhaseSubmissionStatus.EVALUATED
            )
        );
        Predicate isDraft = cb.and(
            cb.isNotNull(ctx.submission().get("id")),
            cb.equal(ctx.submission().get("status"), PhaseSubmissionStatus.DRAFT)
        );
        Predicate isNotStarted = cb.isNull(ctx.submission().get("id"));
        Predicate isEvaluationFinalized = cb.and(
            cb.isNotNull(ctx.submission().get("id")),
            cb.isTrue(ctx.submission().get("evaluationFinalized"))
        );
        Predicate isR3Shortlisted = buildRound3ShortlistedPredicate(cb, ctx.round2(), ctx.round3());
        Predicate isR2Rejected = buildRound2RejectedPredicate(cb, ctx.round2(), ctx.round3());

        cq.multiselect(
            cb.count(ctx.team()),
            countMatching(cb, isSubmittedFamily),
            countMatching(cb, isDraft),
            countMatching(cb, isNotStarted),
            countMatching(cb, isEvaluationFinalized),
            countMatching(cb, isR3Shortlisted),
            countMatching(cb, isR2Rejected)
        );
        cq.where(buildRound2EligiblePredicate(cb, ctx.round1(), ctx.round2()));

        return entityManager.createQuery(cq).getResultList();
    }

    @Override
    public List<String> findRound2AvailableColleges(UUID round1PhaseId, UUID round2PhaseId) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<String> cq = cb.createQuery(String.class);

        Round2QueryContext ctx = buildQueryContext(
            cb,
            cq,
            round1PhaseId,
            round2PhaseId,
            null,
            false,
            false,
            false
        );

        cq.select(ctx.team().get("collegeName")).distinct(true);
        cq.where(
            cb.isNotNull(ctx.team().get("collegeName")),
            cb.notEqual(cb.trim(ctx.team().get("collegeName")), ""),
            buildRound2EligiblePredicate(cb, ctx.round1(), ctx.round2())
        );
        cq.orderBy(cb.asc(ctx.team().get("collegeName")));

        return entityManager.createQuery(cq).getResultList();
    }

    @Override
    public Page<UUID> findEligibleRound2TeamIdsPage(
        UUID round1PhaseId,
        UUID round2PhaseId,
        UUID round3PhaseId,
        String search,
        String college,
        String submissionStatus,
        String shortlistStatus,
        Pageable pageable
    ) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        boolean hasSearch = search != null && !search.isBlank();

        CriteriaQuery<Long> countCq = cb.createQuery(Long.class);
        Round2QueryContext countCtx = buildQueryContext(
            cb,
            countCq,
            round1PhaseId,
            round2PhaseId,
            round3PhaseId,
            true,
            true,
            hasSearch
        );
        countCq.select(cb.count(countCtx.team()));
        List<Predicate> countPredicates = buildFilterPredicates(
            cb,
            countCtx,
            search,
            college,
            submissionStatus,
            shortlistStatus
        );
        countCq.where(countPredicates.toArray(Predicate[]::new));

        long totalCount = entityManager.createQuery(countCq).getSingleResult();
        if (totalCount == 0L) {
            return new PageImpl<>(List.of(), pageable, 0L);
        }

        CriteriaQuery<UUID> dataCq = cb.createQuery(UUID.class);
        Round2QueryContext dataCtx = buildQueryContext(
            cb,
            dataCq,
            round1PhaseId,
            round2PhaseId,
            round3PhaseId,
            true,
            true,
            hasSearch
        );
        dataCq.select(dataCtx.team().get("id"));
        List<Predicate> dataPredicates = buildFilterPredicates(
            cb,
            dataCtx,
            search,
            college,
            submissionStatus,
            shortlistStatus
        );
        dataCq.where(dataPredicates.toArray(Predicate[]::new));

        Expression<Integer> unsubmittedLastFlag = cb.<Integer>selectCase()
            .when(cb.isNull(dataCtx.submission().get("submittedAt")), 1)
            .otherwise(0);
        dataCq.orderBy(
            cb.asc(unsubmittedLastFlag),
            cb.asc(dataCtx.submission().get("submittedAt")),
            cb.asc(dataCtx.team().get("teamRegistrationId"))
        );

        TypedQuery<UUID> typedQuery = entityManager.createQuery(dataCq);
        if (pageable.isPaged()) {
            typedQuery.setFirstResult((int) pageable.getOffset());
            typedQuery.setMaxResults(pageable.getPageSize());
        }
        List<UUID> ids = typedQuery.getResultList();
        return new PageImpl<>(ids, pageable, totalCount);
    }

    private Round2QueryContext buildQueryContext(
        CriteriaBuilder cb,
        CriteriaQuery<?> cq,
        UUID round1PhaseId,
        UUID round2PhaseId,
        UUID round3PhaseId,
        boolean joinSubmission,
        boolean joinRound3,
        boolean joinLeader
    ) {
        Root<Team> team = cq.from(Team.class);
        JpaRoot<Team> jpaTeam = (JpaRoot<Team>) team;

        UUID safeR1Id = round1PhaseId != null ? round1PhaseId : MISSING_PHASE_SENTINEL;
        UUID safeR2Id = round2PhaseId != null ? round2PhaseId : MISSING_PHASE_SENTINEL;
        UUID safeR3Id = round3PhaseId != null ? round3PhaseId : MISSING_PHASE_SENTINEL;

        JpaEntityJoin<TeamPhaseStatus> r1 = jpaTeam.join(TeamPhaseStatus.class, SqmJoinType.LEFT);
        r1.on(cb.equal(r1.get("team"), team), cb.equal(r1.get("phase").get("id"), safeR1Id));

        JpaEntityJoin<TeamPhaseStatus> r2 = jpaTeam.join(TeamPhaseStatus.class, SqmJoinType.LEFT);
        r2.on(cb.equal(r2.get("team"), team), cb.equal(r2.get("phase").get("id"), safeR2Id));

        JpaEntityJoin<TeamPhaseStatus> r3 = null;
        if (joinRound3) {
            r3 = jpaTeam.join(TeamPhaseStatus.class, SqmJoinType.LEFT);
            r3.on(cb.equal(r3.get("team"), team), cb.equal(r3.get("phase").get("id"), safeR3Id));
        }

        JpaEntityJoin<PhaseSubmission> submission = null;
        if (joinSubmission) {
            submission = jpaTeam.join(PhaseSubmission.class, SqmJoinType.LEFT);
            submission.on(cb.equal(submission.get("team"), team), cb.equal(submission.get("phase").get("id"), safeR2Id));
        }

        JpaEntityJoin<Participant> leader = null;
        if (joinLeader) {
            leader = jpaTeam.join(Participant.class, SqmJoinType.LEFT);
            leader.on(cb.equal(leader.get("team"), team), cb.equal(leader.get("role"), ParticipantRole.LEADER));
        }

        return new Round2QueryContext(team, r1, r2, r3, submission, leader);
    }

    /**
     * Mirrors {@code TeamScoringAndShortlistService.isTeamEligibleForRound2}:
     * teams shortlisted from Round 1 remain eligible for Round 2 unless explicitly marked NOT_ELIGIBLE.
     */
    private Predicate buildRound2EligiblePredicate(
        CriteriaBuilder cb,
        JpaEntityJoin<TeamPhaseStatus> r1,
        JpaEntityJoin<TeamPhaseStatus> r2
    ) {
        Predicate shortlistedFromRound1 = cb.and(
            cb.isNotNull(r1.get("id")),
            cb.or(
                cb.equal(r1.get("eligibilityStatus"), TeamPhaseEligibilityStatus.SHORTLISTED),
                cb.isTrue(r1.get("shortlistedForNextRound"))
            ),
            cb.or(
                cb.isNull(r2.get("id")),
                cb.notEqual(r2.get("eligibilityStatus"), TeamPhaseEligibilityStatus.NOT_ELIGIBLE)
            )
        );
        Predicate directRound2Eligible = cb.and(
            cb.isNull(r1.get("id")),
            cb.isNotNull(r2.get("id")),
            cb.notEqual(r2.get("eligibilityStatus"), TeamPhaseEligibilityStatus.NOT_ELIGIBLE),
            cb.notEqual(r2.get("eligibilityStatus"), TeamPhaseEligibilityStatus.REJECTED)
        );
        return cb.or(shortlistedFromRound1, directRound2Eligible);
    }

    private Predicate buildRound3ShortlistedPredicate(
        CriteriaBuilder cb,
        JpaEntityJoin<TeamPhaseStatus> r2,
        JpaEntityJoin<TeamPhaseStatus> r3
    ) {
        Predicate shortlistedViaRound2 = cb.and(
            cb.isNotNull(r2.get("id")),
            cb.or(
                cb.isTrue(r2.get("shortlistedForNextRound")),
                cb.equal(r2.get("eligibilityStatus"), TeamPhaseEligibilityStatus.SHORTLISTED)
            )
        );
        Predicate eligibleInRound3 = cb.and(
            cb.isNotNull(r3.get("id")),
            cb.not(r3.get("eligibilityStatus").in(
                TeamPhaseEligibilityStatus.NOT_ELIGIBLE,
                TeamPhaseEligibilityStatus.REJECTED
            ))
        );
        return cb.or(shortlistedViaRound2, eligibleInRound3);
    }

    private Predicate buildRound2RejectedPredicate(
        CriteriaBuilder cb,
        JpaEntityJoin<TeamPhaseStatus> r2,
        JpaEntityJoin<TeamPhaseStatus> r3
    ) {
        return cb.and(
            cb.not(buildRound3ShortlistedPredicate(cb, r2, r3)),
            cb.isNotNull(r2.get("id")),
            cb.equal(r2.get("eligibilityStatus"), TeamPhaseEligibilityStatus.REJECTED)
        );
    }

    private List<Predicate> buildFilterPredicates(
        CriteriaBuilder cb,
        Round2QueryContext ctx,
        String search,
        String college,
        String submissionStatus,
        String shortlistStatus
    ) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(buildRound2EligiblePredicate(cb, ctx.round1(), ctx.round2()));

        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            Predicate matchesTeamName = cb.like(cb.lower(ctx.team().get("teamName")), pattern);
            Predicate matchesRegId = cb.like(cb.lower(ctx.team().get("teamRegistrationId")), pattern);
            if (ctx.leader() != null) {
                Predicate matchesLeader = cb.and(
                    cb.isNotNull(ctx.leader().get("id")),
                    cb.like(cb.lower(ctx.leader().get("fullName")), pattern)
                );
                predicates.add(cb.or(matchesTeamName, matchesRegId, matchesLeader));
            } else {
                predicates.add(cb.or(matchesTeamName, matchesRegId));
            }
        }

        if (college != null && !college.isBlank()) {
            predicates.add(
                cb.equal(
                    cb.lower(ctx.team().get("collegeName")),
                    college.trim().toLowerCase(Locale.ROOT)
                )
            );
        }

        if (submissionStatus != null && !submissionStatus.isBlank() && !"ALL".equalsIgnoreCase(submissionStatus.trim())) {
            String normalizedSub = submissionStatus.trim().toUpperCase(Locale.ROOT);
            if ("NOT_STARTED".equals(normalizedSub)) {
                predicates.add(cb.isNull(ctx.submission().get("id")));
            } else {
                try {
                    PhaseSubmissionStatus parsedStatus = PhaseSubmissionStatus.valueOf(normalizedSub);
                    predicates.add(
                        cb.and(
                            cb.isNotNull(ctx.submission().get("id")),
                            cb.equal(ctx.submission().get("status"), parsedStatus)
                        )
                    );
                } catch (IllegalArgumentException ex) {
                    predicates.add(cb.disjunction());
                }
            }
        }

        if (shortlistStatus != null && !shortlistStatus.isBlank() && !"ALL".equalsIgnoreCase(shortlistStatus.trim())) {
            String normalizedShortlist = shortlistStatus.trim().toUpperCase(Locale.ROOT);
            switch (normalizedShortlist) {
                case "SHORTLISTED" -> predicates.add(
                    buildRound3ShortlistedPredicate(cb, ctx.round2(), ctx.round3())
                );
                case "REJECTED" -> predicates.add(
                    buildRound2RejectedPredicate(cb, ctx.round2(), ctx.round3())
                );
                case "PENDING_REVIEW" -> predicates.add(
                    cb.and(
                        cb.not(buildRound3ShortlistedPredicate(cb, ctx.round2(), ctx.round3())),
                        cb.or(
                            cb.isNull(ctx.round2().get("id")),
                            cb.notEqual(ctx.round2().get("eligibilityStatus"), TeamPhaseEligibilityStatus.REJECTED)
                        )
                    )
                );
                default -> predicates.add(cb.disjunction());
            }
        }

        return predicates;
    }

    private Expression<Long> countMatching(CriteriaBuilder cb, Predicate condition) {
        return cb.sum(
            cb.<Long>selectCase()
                .when(condition, 1L)
                .otherwise(0L)
        );
    }

    private record Round2QueryContext(
        Root<Team> team,
        JpaEntityJoin<TeamPhaseStatus> round1,
        JpaEntityJoin<TeamPhaseStatus> round2,
        JpaEntityJoin<TeamPhaseStatus> round3,
        JpaEntityJoin<PhaseSubmission> submission,
        JpaEntityJoin<Participant> leader
    ) {
    }
}
