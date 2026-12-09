import type {
  AdminAttemptDetail,
  AdminAttemptSecurityEvent,
  AdminTeamAttemptReviewResponse,
  AdminTeamMemberAttempt,
} from '../types/admin';

function toFiniteNumber(value: unknown, fallback = 0): number {
  return typeof value === 'number' && Number.isFinite(value) ? value : fallback;
}

function toNullableFiniteNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

function normalizeSecurityEvent(raw: unknown): AdminAttemptSecurityEvent | null {
  if (!raw || typeof raw !== 'object') {
    return null;
  }
  const obj = raw as Record<string, unknown>;
  if (typeof obj.eventId !== 'string' || typeof obj.eventType !== 'string') {
    return null;
  }
  return {
    eventId: obj.eventId,
    eventType: obj.eventType as AdminAttemptSecurityEvent['eventType'],
    severity: (typeof obj.severity === 'string'
      ? obj.severity
      : 'INFO') as AdminAttemptSecurityEvent['severity'],
    eventDetails: typeof obj.eventDetails === 'string' ? obj.eventDetails : null,
    occurredAt: typeof obj.occurredAt === 'string' ? obj.occurredAt : '',
  };
}

function normalizeAttemptDetail(raw: unknown): AdminAttemptDetail | null {
  if (!raw || typeof raw !== 'object') {
    return null;
  }
  const obj = raw as Record<string, unknown>;
  if (typeof obj.attemptId !== 'string') {
    return null;
  }
  const securityEvents = Array.isArray(obj.securityEvents)
    ? obj.securityEvents
        .map(normalizeSecurityEvent)
        .filter((item): item is AdminAttemptSecurityEvent => item !== null)
    : [];

  return {
    attemptId: obj.attemptId,
    attemptNumber: toFiniteNumber(obj.attemptNumber, 1),
    status: (typeof obj.status === 'string'
      ? obj.status
      : 'IN_PROGRESS') as AdminAttemptDetail['status'],
    startedAt: typeof obj.startedAt === 'string' ? obj.startedAt : '',
    deadlineAt: typeof obj.deadlineAt === 'string' ? obj.deadlineAt : '',
    submittedAt: typeof obj.submittedAt === 'string' ? obj.submittedAt : null,
    autoSubmitted: Boolean(obj.autoSubmitted),
    answeredCount: toFiniteNumber(obj.answeredCount, 0),
    totalQuestions: toFiniteNumber(obj.totalQuestions, 0),
    score: toNullableFiniteNumber(obj.score),
    maxPossibleScore: toNullableFiniteNumber(obj.maxPossibleScore),
    usedInTeamScore: Boolean(obj.usedInTeamScore),
    suspiciousEventCount: toFiniteNumber(obj.suspiciousEventCount, securityEvents.length),
    tabSwitchCount: toFiniteNumber(obj.tabSwitchCount, 0),
    fullscreenExitCount: toFiniteNumber(obj.fullscreenExitCount, 0),
    flaggedForReview: Boolean(obj.flaggedForReview),
    reviewFlagReason: typeof obj.reviewFlagReason === 'string' ? obj.reviewFlagReason : null,
    securityEvents,
  };
}

function normalizeMemberAttempt(raw: unknown): AdminTeamMemberAttempt | null {
  if (!raw || typeof raw !== 'object') {
    return null;
  }
  const obj = raw as Record<string, unknown>;
  if (typeof obj.participantId !== 'string') {
    return null;
  }

  const attempts = Array.isArray(obj.attempts)
    ? obj.attempts
        .map(normalizeAttemptDetail)
        .filter((item): item is AdminAttemptDetail => item !== null)
    : [];

  const derivedEvents = attempts.reduce((sum, a) => sum + a.suspiciousEventCount, 0);
  const derivedTabs = attempts.reduce((sum, a) => sum + a.tabSwitchCount, 0);
  const derivedFsExits = attempts.reduce((sum, a) => sum + a.fullscreenExitCount, 0);
  const derivedFlagged = attempts.some((a) => a.flaggedForReview);

  return {
    participantId: obj.participantId,
    fullName: typeof obj.fullName === 'string' ? obj.fullName : 'Participant',
    email: typeof obj.email === 'string' ? obj.email : '—',
    department: typeof obj.department === 'string' ? obj.department : '—',
    role: (typeof obj.role === 'string' ? obj.role : 'MEMBER') as AdminTeamMemberAttempt['role'],
    attemptStatus: (typeof obj.attemptStatus === 'string'
      ? obj.attemptStatus
      : 'NOT_STARTED') as AdminTeamMemberAttempt['attemptStatus'],
    countedAttemptId: typeof obj.countedAttemptId === 'string' ? obj.countedAttemptId : null,
    countedAttemptNumber: toNullableFiniteNumber(obj.countedAttemptNumber),
    individualScore: toFiniteNumber(obj.individualScore, 0),
    attempts,
    totalSecurityEvents: toFiniteNumber(obj.totalSecurityEvents, derivedEvents),
    tabSwitchCount: toFiniteNumber(obj.tabSwitchCount, derivedTabs),
    fullscreenExitCount: toFiniteNumber(obj.fullscreenExitCount, derivedFsExits),
    flaggedForReview:
      typeof obj.flaggedForReview === 'boolean' ? obj.flaggedForReview : derivedFlagged,
  };
}

/**
 * Normalizes `AdminTeamAttemptReviewResponse` payloads across full and legacy backend
 * shapes so optional/missing collections and security counters never crash UI rendering.
 */
export function normalizeTeamAttemptReviewResponse(raw: unknown): AdminTeamAttemptReviewResponse {
  const obj = raw && typeof raw === 'object' ? (raw as Record<string, unknown>) : {};
  const members = Array.isArray(obj.members)
    ? obj.members
        .map(normalizeMemberAttempt)
        .filter((item): item is AdminTeamMemberAttempt => item !== null)
    : [];

  const derivedTotalSecurity = members.reduce((sum, m) => sum + m.totalSecurityEvents, 0);
  const derivedFlaggedAttempts = members.reduce(
    (sum, m) => sum + m.attempts.filter((a) => a.flaggedForReview).length,
    0
  );

  const totalSecurityEvents = toFiniteNumber(obj.totalSecurityEvents, derivedTotalSecurity);
  const flaggedAttemptsCount = toFiniteNumber(obj.flaggedAttemptsCount, derivedFlaggedAttempts);

  return {
    quizId: typeof obj.quizId === 'string' ? obj.quizId : '',
    quizTitle: typeof obj.quizTitle === 'string' ? obj.quizTitle : 'Quiz',
    phaseCode: (typeof obj.phaseCode === 'string'
      ? obj.phaseCode
      : 'ROUND_1') as AdminTeamAttemptReviewResponse['phaseCode'],
    teamId: typeof obj.teamId === 'string' ? obj.teamId : '',
    teamRegistrationId:
      typeof obj.teamRegistrationId === 'string' ? obj.teamRegistrationId : '—',
    teamName: typeof obj.teamName === 'string' ? obj.teamName : 'Unknown Team',
    collegeName: typeof obj.collegeName === 'string' ? obj.collegeName : '—',
    totalRegisteredMembers: toFiniteNumber(obj.totalRegisteredMembers, members.length),
    attemptedMembersCount: toFiniteNumber(obj.attemptedMembersCount, 0),
    completedAttemptsCount: toFiniteNumber(obj.completedAttemptsCount, 0),
    absentMembersCount: toFiniteNumber(obj.absentMembersCount, 0),
    totalScoreSum: toFiniteNumber(obj.totalScoreSum, 0),
    teamAverageScore: toFiniteNumber(obj.teamAverageScore, 0),
    qualifyingMark: toFiniteNumber(obj.qualifyingMark, 0),
    meetsQualifyingMark: Boolean(obj.meetsQualifyingMark),
    round1Status: (typeof obj.round1Status === 'string'
      ? obj.round1Status
      : 'ELIGIBLE') as AdminTeamAttemptReviewResponse['round1Status'],
    shortlistedForRound2: Boolean(obj.shortlistedForRound2),
    members,
    totalSecurityEvents,
    flaggedAttemptsCount,
    hasFlaggedAttempts:
      typeof obj.hasFlaggedAttempts === 'boolean'
        ? obj.hasFlaggedAttempts
        : flaggedAttemptsCount > 0,
  };
}
