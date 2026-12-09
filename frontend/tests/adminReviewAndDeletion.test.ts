import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizeTeamAttemptReviewResponse } from '../src/utils/adminReviewNormalizer.ts';
import {
  buildArchiveQuizPayload,
  resolveQuizDeleteDialogState,
} from '../src/utils/quizDeleteState.ts';
import type { AdminQuiz } from '../src/types/admin.ts';

test('normalizer handles empty security events and team with no attempts cleanly', () => {
  const result = normalizeTeamAttemptReviewResponse({
    quizId: 'quiz-1',
    quizTitle: 'Engineering Olympiad',
    phaseCode: 'ROUND_1',
    teamId: 'team-1',
    teamRegistrationId: 'TH27-SIM-0001',
    teamName: 'Zero Attempts',
    collegeName: 'PSG Tech',
    totalRegisteredMembers: 2,
    attemptedMembersCount: 0,
    completedAttemptsCount: 0,
    absentMembersCount: 2,
    totalScoreSum: 0,
    teamAverageScore: 0,
    qualifyingMark: 40,
    meetsQualifyingMark: false,
    round1Status: 'ELIGIBLE',
    shortlistedForRound2: false,
    members: [
      {
        participantId: 'p-1',
        fullName: 'Alice',
        email: 'alice@psgtech.ac.in',
        department: 'Mechanical',
        role: 'LEADER',
        attemptStatus: 'NOT_STARTED',
        countedAttemptId: null,
        countedAttemptNumber: null,
        individualScore: 0,
        attempts: [],
        totalSecurityEvents: 0,
        tabSwitchCount: 0,
        fullscreenExitCount: 0,
        flaggedForReview: false,
      },
    ],
    totalSecurityEvents: 0,
    flaggedAttemptsCount: 0,
    hasFlaggedAttempts: false,
  });

  assert.equal(result.members.length, 1);
  assert.deepEqual(result.members[0].attempts, []);
  assert.equal(result.totalSecurityEvents, 0);
  assert.equal(result.hasFlaggedAttempts, false);
});

test('normalizer safely upgrades older incomplete backend responses missing securityEvents and counters', () => {
  const legacyPayload = {
    quizId: 'quiz-legacy',
    quizTitle: 'Legacy Olympiad',
    phaseCode: 'ROUND_1',
    teamId: 'team-legacy',
    teamRegistrationId: 'TH27-SIM-0002',
    teamName: 'Legacy Team',
    collegeName: 'CIT',
    totalRegisteredMembers: 1,
    attemptedMembersCount: 1,
    completedAttemptsCount: 1,
    absentMembersCount: 0,
    totalScoreSum: 80,
    teamAverageScore: 80,
    qualifyingMark: 50,
    meetsQualifyingMark: true,
    round1Status: 'ELIGIBLE',
    shortlistedForRound2: false,
    members: [
      {
        participantId: 'p-2',
        fullName: 'Bob',
        email: 'bob@cit.edu.in',
        department: 'EEE',
        role: 'LEADER',
        attemptStatus: 'SUBMITTED',
        countedAttemptId: 'att-1',
        countedAttemptNumber: 1,
        individualScore: 80,
        attempts: [
          {
            attemptId: 'att-1',
            attemptNumber: 1,
            status: 'SUBMITTED',
            startedAt: '2027-01-01T10:00:00Z',
            deadlineAt: '2027-01-01T10:30:00Z',
            submittedAt: '2027-01-01T10:20:00Z',
            autoSubmitted: false,
            answeredCount: 20,
            totalQuestions: 20,
            score: 80,
            maxPossibleScore: 100,
            usedInTeamScore: true,
            // securityEvents, suspiciousEventCount, etc. intentionally omitted
          },
        ],
      },
    ],
  };

  const normalized = normalizeTeamAttemptReviewResponse(legacyPayload);
  assert.equal(normalized.members.length, 1);
  assert.equal(normalized.members[0].attempts.length, 1);
  assert.deepEqual(normalized.members[0].attempts[0].securityEvents, []);
  assert.equal(normalized.members[0].attempts[0].suspiciousEventCount, 0);
  assert.equal(normalized.members[0].totalSecurityEvents, 0);
  assert.equal(normalized.totalSecurityEvents, 0);
  assert.equal(normalized.hasFlaggedAttempts, false);
});

test('normalizer preserves completed attempts with populated security events and flags', () => {
  const populated = normalizeTeamAttemptReviewResponse({
    quizId: 'quiz-2',
    quizTitle: 'Secure Olympiad',
    phaseCode: 'ROUND_1',
    teamId: 'team-2',
    teamRegistrationId: 'TH27-SIM-0003',
    teamName: 'Populated Team',
    collegeName: 'KCT',
    members: [
      {
        participantId: 'p-3',
        fullName: 'Carol',
        email: 'carol@kct.ac.in',
        department: 'Civil',
        role: 'LEADER',
        attemptStatus: 'SUBMITTED',
        countedAttemptId: 'att-3',
        countedAttemptNumber: 1,
        individualScore: 76,
        attempts: [
          {
            attemptId: 'att-3',
            attemptNumber: 1,
            status: 'SUBMITTED',
            startedAt: '2027-01-01T10:00:00Z',
            deadlineAt: '2027-01-01T10:30:00Z',
            submittedAt: '2027-01-01T10:25:00Z',
            autoSubmitted: false,
            answeredCount: 20,
            totalQuestions: 20,
            score: 76,
            maxPossibleScore: 100,
            usedInTeamScore: true,
            suspiciousEventCount: 3,
            tabSwitchCount: 2,
            fullscreenExitCount: 1,
            flaggedForReview: true,
            reviewFlagReason: 'Threshold exceeded',
            securityEvents: [
              {
                eventId: 'evt-1',
                eventType: 'TAB_SWITCH',
                severity: 'WARN',
                eventDetails: 'tab_visibility_hidden',
                occurredAt: '2027-01-01T10:05:00Z',
              },
            ],
          },
        ],
      },
    ],
  });

  assert.equal(populated.totalSecurityEvents, 3);
  assert.equal(populated.hasFlaggedAttempts, true);
  assert.equal(populated.members[0].flaggedForReview, true);
  assert.equal(populated.members[0].attempts[0].securityEvents.length, 1);
  assert.equal(populated.members[0].attempts[0].securityEvents[0].eventType, 'TAB_SWITCH');
});

test('quiz delete dialog permits deletion only when zero attempts and no 409 conflict', () => {
  const cleanQuiz = { attemptCount: 0, status: 'DRAFT' as const };
  assert.deepEqual(resolveQuizDeleteDialogState(cleanQuiz, false), {
    isDeletionBlocked: false,
    canConfirmDelete: true,
    canArchiveQuiz: false,
    isAlreadyArchived: false,
  });

  // Backend returns 409 conflict (e.g. concurrent attempt started or team_quiz_results exist)
  assert.deepEqual(resolveQuizDeleteDialogState(cleanQuiz, true), {
    isDeletionBlocked: true,
    canConfirmDelete: false,
    canArchiveQuiz: true,
    isAlreadyArchived: false,
  });

  // Quiz already has attempts -> Confirm Delete disabled/hidden immediately, Archive offered
  const attemptedOpenQuiz = { attemptCount: 4, status: 'OPEN' as const };
  assert.deepEqual(resolveQuizDeleteDialogState(attemptedOpenQuiz, false), {
    isDeletionBlocked: true,
    canConfirmDelete: false,
    canArchiveQuiz: true,
    isAlreadyArchived: false,
  });

  // Already archived quiz with attempts -> neither delete nor redundant archive shown
  const archivedQuiz = { attemptCount: 4, status: 'ARCHIVED' as const };
  assert.deepEqual(resolveQuizDeleteDialogState(archivedQuiz, true), {
    isDeletionBlocked: true,
    canConfirmDelete: false,
    canArchiveQuiz: false,
    isAlreadyArchived: true,
  });
});

test('buildArchiveQuizPayload sets status ARCHIVED while preserving configuration and scores metadata', () => {
  const sampleQuiz: AdminQuiz = {
    id: 'q-1',
    phaseId: 'ph-1',
    phaseCode: 'ROUND_1',
    phaseTitle: 'Round 1',
    title: 'Engineering Olympiad',
    description: 'Desc',
    instructions: 'Instr',
    status: 'OPEN',
    durationMinutes: 45,
    openAt: '2027-01-01T09:00:00Z',
    closeAt: '2027-01-01T18:00:00Z',
    totalMarks: 100,
    defaultMarksPerQuestion: 4,
    qualifyingMark: 50,
    negativeMarkingEnabled: true,
    defaultNegativeMarks: 1,
    maxAttempts: 1,
    randomizeQuestions: true,
    randomizeOptions: true,
    zeroForUnanswered: true,
    resultsVisibleImmediately: false,
    resultsPublished: true,
    resultsPublishedAt: '2027-01-01T19:00:00Z',
    activeQuestionCount: 25,
    attemptCount: 12,
    createdAt: '2027-01-01T08:00:00Z',
    updatedAt: '2027-01-01T19:00:00Z',
    fullscreenRequired: true,
    tabSwitchWarningsEnabled: true,
    maxPermittedViolations: 5,
    violationResponsePolicy: 'FLAG_FOR_REVIEW',
  };

  const payload = buildArchiveQuizPayload(sampleQuiz);
  assert.equal(payload.status, 'ARCHIVED');
  assert.equal(payload.durationMinutes, 45);
  assert.equal(payload.qualifyingMark, 50);
  assert.equal(payload.resultsPublished, true);
  assert.equal(payload.fullscreenRequired, true);
});
