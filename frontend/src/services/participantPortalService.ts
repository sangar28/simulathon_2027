import { getJson, postJson, putJson } from './apiClient';
import type {
  ClientExamSecurityEventType,
  ExamViolationPolicy,
} from '../utils/examSecurityEngine';

export type ParticipantQuizStatus = 'DRAFT' | 'SCHEDULED' | 'OPEN' | 'CLOSED' | 'ARCHIVED';
export type ParticipantPhaseCode = 'ROUND_1' | 'ROUND_2' | 'ROUND_3';
export type ParticipantPhaseStatus = 'DRAFT' | 'SCHEDULED' | 'OPEN' | 'CLOSED';
export type ParticipantOptionLabel = 'A' | 'B' | 'C' | 'D';
export type ParticipantExamEventSeverity = 'INFO' | 'WARN' | 'ALERT';
export type ParticipantQuizAttemptStatus =
  | 'IN_PROGRESS'
  | 'SUBMITTED'
  | 'AUTO_SUBMITTED'
  | 'EXPIRED'
  | 'CANCELLED';
export type ParticipantTeamEligibilityStatus =
  | 'NOT_ELIGIBLE'
  | 'ELIGIBLE'
  | 'IN_PROGRESS'
  | 'SUBMITTED'
  | 'SHORTLISTED'
  | 'REJECTED'
  | 'FINALIST'
  | 'WINNER';
export type ParticipantShortlistDecision =
  | 'SHORTLISTED'
  | 'NOT_SHORTLISTED'
  | 'PENDING_REVIEW';

/** Mirrors backend `com.simulathon.dto.ParticipantQuizSummaryDto`. */
export interface ParticipantQuizSummary {
  quizId: string;
  phaseCode: ParticipantPhaseCode;
  phaseTitle: string;
  title: string;
  description: string | null;
  instructions: string | null;
  status: ParticipantQuizStatus;
  durationMinutes: number;
  openAt: string;
  closeAt: string;
  totalMarks: number;
  defaultMarksPerQuestion: number;
  negativeMarkingEnabled: boolean;
  defaultNegativeMarks: number;
  maxAttempts: number;
  questionCount: number;
  zeroForUnanswered: boolean;
  resultsVisibleImmediately: boolean;
  resultsPublished: boolean;
  eligible: boolean;
  canStartNewAttempt: boolean;
  attemptsUsed: number;
  activeAttemptId: string | null;
  activeAttemptDeadlineAt: string | null;
  serverTime: string;
  fullscreenRequired: boolean;
  tabSwitchWarningsEnabled: boolean;
  maxPermittedViolations: number;
  violationResponsePolicy: ExamViolationPolicy;
}

/** Mirrors backend `com.simulathon.dto.ParticipantQuizOptionDto`. */
export interface ParticipantQuizOption {
  id: string;
  optionLabel: ParticipantOptionLabel;
  optionText: string;
}

/** Mirrors backend `com.simulathon.dto.ParticipantQuizQuestionDto`. */
export interface ParticipantQuizQuestion {
  questionId: string;
  displayOrder: number;
  category: string | null;
  questionType: 'SINGLE_CHOICE';
  questionText: string;
  marks: number;
  negativeMarks: number;
  options: ParticipantQuizOption[];
  selectedOptionId: string | null;
}

/** Mirrors backend `com.simulathon.dto.ParticipantQuizAttemptViewDto`. */
export interface ParticipantQuizAttemptView {
  attemptId: string;
  quizId: string;
  quizTitle: string;
  attemptNumber: number;
  status: ParticipantQuizAttemptStatus;
  startedAt: string;
  durationMinutesSnapshot: number;
  deadlineAt: string;
  submittedAt: string | null;
  autoSubmitted: boolean;
  totalQuestions: number;
  answeredCount: number;
  questions: ParticipantQuizQuestion[];
  serverTime: string;
  fullscreenRequired: boolean;
  tabSwitchWarningsEnabled: boolean;
  maxPermittedViolations: number;
  violationResponsePolicy: ExamViolationPolicy;
  violationCount: number;
  tabSwitchCount: number;
  fullscreenExitCount: number;
  flaggedForReview: boolean;
}

/** Mirrors backend `com.simulathon.dto.RecordSecurityEventRequest`. */
export interface RecordSecurityEventRequest {
  eventType: ClientExamSecurityEventType;
  details?: string | null;
  clientTimestamp?: string | null;
}

/** Mirrors backend `com.simulathon.dto.ParticipantSecurityEventResponse`. */
export interface ParticipantSecurityEventResponse {
  recorded: boolean;
  eventType: ClientExamSecurityEventType;
  severity: ParticipantExamEventSeverity;
  violationCount: number;
  tabSwitchCount: number;
  fullscreenExitCount: number;
  maxPermittedViolations: number;
  violationResponsePolicy: ExamViolationPolicy;
  flaggedForReview: boolean;
  thresholdReached: boolean;
  attemptStatus: ParticipantQuizAttemptStatus;
  autoSubmitted: boolean;
  serverTime: string;
  warningMessage: string | null;
}

/** Mirrors backend `com.simulathon.dto.SaveQuizAnswerRequest`. */
export interface SaveQuizAnswerRequest {
  questionId: string;
  selectedOptionId: string | null;
}

/** Mirrors backend `com.simulathon.dto.ParticipantAnswerSaveResponse`. */
export interface ParticipantAnswerSaveResponse {
  attemptId: string;
  questionId: string;
  selectedOptionId: string | null;
  answeredCount: number;
  totalQuestions: number;
  savedAt: string;
  deadlineAt: string;
}

/** Mirrors backend `com.simulathon.dto.ParticipantQuizSubmissionResponse`. */
export interface ParticipantQuizSubmissionResponse {
  attemptId: string;
  quizId: string;
  quizTitle: string;
  attemptNumber: number;
  status: ParticipantQuizAttemptStatus;
  startedAt: string;
  deadlineAt: string;
  submittedAt: string | null;
  autoSubmitted: boolean;
  totalQuestions: number;
  answeredCount: number;
  resultsAvailable: boolean;
  score: number | null;
  maxPossibleScore: number | null;
}

/** Mirrors backend `com.simulathon.dto.ParticipantQuizResultDto`. */
export interface ParticipantQuizResult {
  quizId: string;
  quizTitle: string;
  resultsAvailable: boolean;
  individualScore: number | null;
  maxPossibleScore: number | null;
  teamAverageScore: number | null;
  qualifyingMark: number | null;
  meetsQualifyingMark: boolean | null;
  round1Status: ParticipantTeamEligibilityStatus | null;
  shortlistedForRound2: boolean;
  hasCompletedAttempt: boolean;
  latestAttemptStatus: ParticipantQuizAttemptStatus | null;
  attemptsUsed: number;
  maxAttempts: number;
  totalRegisteredMembers: number | null;
  attemptedMembersCount: number | null;
  completedAttemptsCount: number | null;
  absentMembersCount: number | null;
  totalScoreSum: number | null;
}

/** Mirrors backend `com.simulathon.dto.ParticipantPhaseOverviewDto`. */
export interface ParticipantPhaseOverview {
  phaseCode: ParticipantPhaseCode;
  displayOrder: number;
  title: string;
  description: string | null;
  instructions: string | null;
  timezone: string;
  startAt: string | null;
  endAt: string | null;
  status: ParticipantPhaseStatus;
  enabled: boolean;
  teamEligibilityStatus: ParticipantTeamEligibilityStatus;
  shortlistDecision: ParticipantShortlistDecision;
  shortlistedForNextRound: boolean;
  decidedAt: string | null;
  round2Unlocked: boolean;
  submissionOpenAt: string | null;
  submissionDeadlineAt: string | null;
  eventDate: string | null;
  reportingTime: string | null;
  eventStartTime: string | null;
  eventEndTime: string | null;
  venue: string | null;
  serverTime: string;
}

/** Mirrors backend `com.simulathon.dto.ParticipantPhaseAccessDto`. */
export interface ParticipantPhaseAccess {
  phaseCode: ParticipantPhaseCode;
  title: string;
  description: string | null;
  instructions: string | null;
  timezone: string;
  startAt: string | null;
  endAt: string | null;
  status: ParticipantPhaseStatus;
  teamEligibilityStatus: ParticipantTeamEligibilityStatus;
  shortlistDecision: ParticipantShortlistDecision;
  decidedAt: string | null;
  problemStatementTitle: string | null;
  problemStatementContent: string | null;
  problemStatementPublishedAt: string | null;
  submissionOpenAt: string | null;
  submissionDeadlineAt: string | null;
  eventDate: string | null;
  reportingTime: string | null;
  eventStartTime: string | null;
  eventEndTime: string | null;
  venue: string | null;
  serverTime: string;
}

export async function listParticipantQuizzes(
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantQuizSummary[]> {
  return getJson<ParticipantQuizSummary[]>('/api/v1/participant/quizzes', {
    token: accessToken,
    signal,
    authScope: 'participant',
  });
}

export async function getParticipantQuizInfo(
  quizId: string,
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantQuizSummary> {
  return getJson<ParticipantQuizSummary>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}`,
    {
      token: accessToken,
      signal,
      authScope: 'participant',
    }
  );
}

export async function startParticipantQuizAttempt(
  quizId: string,
  accessToken: string
): Promise<ParticipantQuizAttemptView> {
  return postJson<Record<string, never>, ParticipantQuizAttemptView>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}/attempts`,
    {},
    {
      token: accessToken,
      authScope: 'participant',
    }
  );
}

export async function getParticipantActiveAttempt(
  quizId: string,
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantQuizAttemptView> {
  return getJson<ParticipantQuizAttemptView>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}/attempts/active`,
    {
      token: accessToken,
      signal,
      authScope: 'participant',
    }
  );
}

export async function getParticipantAttempt(
  quizId: string,
  attemptId: string,
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantQuizAttemptView> {
  return getJson<ParticipantQuizAttemptView>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}/attempts/${encodeURIComponent(
      attemptId
    )}`,
    {
      token: accessToken,
      signal,
      authScope: 'participant',
    }
  );
}

export async function saveParticipantQuizAnswer(
  quizId: string,
  attemptId: string,
  payload: SaveQuizAnswerRequest,
  accessToken: string
): Promise<ParticipantAnswerSaveResponse> {
  return putJson<SaveQuizAnswerRequest, ParticipantAnswerSaveResponse>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}/attempts/${encodeURIComponent(
      attemptId
    )}/answers`,
    payload,
    {
      token: accessToken,
      authScope: 'participant',
    }
  );
}

export async function submitParticipantQuizAttempt(
  quizId: string,
  attemptId: string,
  accessToken: string
): Promise<ParticipantQuizSubmissionResponse> {
  return postJson<Record<string, never>, ParticipantQuizSubmissionResponse>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}/attempts/${encodeURIComponent(
      attemptId
    )}/submit`,
    {},
    {
      token: accessToken,
      authScope: 'participant',
    }
  );
}

export async function getParticipantQuizResult(
  quizId: string,
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantQuizResult> {
  return getJson<ParticipantQuizResult>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}/result`,
    {
      token: accessToken,
      signal,
      authScope: 'participant',
    }
  );
}

export interface ParticipantShortlistStatus {
  teamRegistrationId: string;
  teamName: string;
  isTeamLeader: boolean;
  shortlistDecision: ParticipantShortlistDecision;
  round1EligibilityStatus: ParticipantTeamEligibilityStatus;
  round2EligibilityStatus: ParticipantTeamEligibilityStatus;
  round3EligibilityStatus: ParticipantTeamEligibilityStatus;
  round2Eligible: boolean;
  round2PhasePublished: boolean;
  round2Unlocked: boolean;
  decidedAt: string | null;
}

export async function getParticipantShortlistStatus(
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantShortlistStatus> {
  return getJson<ParticipantShortlistStatus>('/api/v1/participant/phases/shortlist-status', {
    token: accessToken,
    authScope: 'participant',
    signal,
  });
}

export async function listParticipantPhases(
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantPhaseOverview[]> {
  return getJson<ParticipantPhaseOverview[]>('/api/v1/participant/phases', {
    token: accessToken,
    signal,
    authScope: 'participant',
  });
}

export async function getParticipantPhaseAccess(
  phaseCode: ParticipantPhaseCode,
  accessToken: string,
  signal?: AbortSignal
): Promise<ParticipantPhaseAccess> {
  return getJson<ParticipantPhaseAccess>(
    `/api/v1/participant/phases/${encodeURIComponent(phaseCode)}/access`,
    {
      token: accessToken,
      signal,
      authScope: 'participant',
    }
  );
}

export async function recordParticipantSecurityEvent(
  quizId: string,
  attemptId: string,
  payload: RecordSecurityEventRequest,
  accessToken: string
): Promise<ParticipantSecurityEventResponse> {
  return postJson<RecordSecurityEventRequest, ParticipantSecurityEventResponse>(
    `/api/v1/participant/quizzes/${encodeURIComponent(quizId)}/attempts/${encodeURIComponent(
      attemptId
    )}/security-events`,
    payload,
    {
      token: accessToken,
      authScope: 'participant',
    }
  );
}
