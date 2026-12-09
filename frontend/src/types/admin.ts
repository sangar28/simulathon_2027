// TypeScript contracts mirroring backend Java DTOs and enums for THIRAN 2027 Admin APIs.
// Note: Java UUID, BigDecimal, OffsetDateTime, LocalDate, and LocalTime serialize as JSON
// string/number representations via Jackson.

export type PhaseCode = 'ROUND_1' | 'ROUND_2' | 'ROUND_3';

export type PhaseStatus = 'DRAFT' | 'SCHEDULED' | 'OPEN' | 'CLOSED';

export type QuizStatus = 'DRAFT' | 'SCHEDULED' | 'OPEN' | 'CLOSED' | 'ARCHIVED';

export type OptionLabel = 'A' | 'B' | 'C' | 'D';

export type QuestionType = 'SINGLE_CHOICE';

export type QuizImportStatus =
  | 'UPLOADED'
  | 'VALIDATED'
  | 'VALIDATION_FAILED'
  | 'IMPORTED'
  | 'CANCELLED'
  | 'FAILED';

export type QuizAttemptStatus =
  | 'IN_PROGRESS'
  | 'SUBMITTED'
  | 'AUTO_SUBMITTED'
  | 'EXPIRED'
  | 'CANCELLED';

export type ExamViolationPolicy =
  | 'WARN_ONLY'
  | 'FLAG_FOR_REVIEW'
  | 'PAUSE_ON_THRESHOLD'
  | 'AUTO_SUBMIT';

export type QuizAttemptEventType =
  | 'ATTEMPT_STARTED'
  | 'ANSWER_SAVED'
  | 'ATTEMPT_SUBMITTED'
  | 'ATTEMPT_AUTO_SUBMITTED'
  | 'TAB_HIDDEN'
  | 'TAB_SWITCH'
  | 'WINDOW_BLUR'
  | 'FULLSCREEN_EXIT'
  | 'FULLSCREEN_REENTER'
  | 'COPY_ATTEMPT'
  | 'PASTE_ATTEMPT'
  | 'CONTEXT_MENU_ATTEMPT'
  | 'EXAM_PAUSED_THRESHOLD'
  | 'SHORTCUT_ATTEMPT'
  | 'SUSPICIOUS_REQUEST_PATTERN'
  | 'RATE_LIMIT_TRIGGERED'
  | 'OTHER';

export type QuizEventSeverity = 'INFO' | 'WARN' | 'ALERT';

export type ParticipantRole = 'LEADER' | 'MEMBER';

export type TeamPhaseEligibilityStatus =
  | 'NOT_ELIGIBLE'
  | 'ELIGIBLE'
  | 'IN_PROGRESS'
  | 'SUBMITTED'
  | 'SHORTLISTED'
  | 'REJECTED'
  | 'FINALIST'
  | 'WINNER';

export type ShortlistDecisionType =
  | 'SHORTLISTED'
  | 'REJECTED'
  | 'ELIGIBILITY_GRANTED'
  | 'ELIGIBILITY_REVOKED'
  | 'EVALUATION_UPDATED';

export type ManualShortlistDecision = Extract<ShortlistDecisionType, 'SHORTLISTED' | 'REJECTED'>;

// ---------------------------------------------------------------------------
// Admin Authentication & Profile
// ---------------------------------------------------------------------------

export type AdminRole = 'SUPER_ADMIN' | 'ADMIN';

/** Mirrors backend `com.simulathon.dto.AdminLoginRequest`. */
export interface AdminLoginRequest {
  username: string;
  password: string;
}

/** Mirrors backend `com.simulathon.dto.AdminSummaryDto`. */
export interface AdminSummary {
  id: string;
  username: string;
  role: AdminRole;
}

/** Mirrors backend `com.simulathon.dto.AdminLoginResponse`. */
export interface AdminLoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInMs: number;
  admin: AdminSummary;
}

/**
 * Mirrors backend `com.simulathon.security.AuthenticatedUser` returned by
 * `GET /api/v1/admin/me`.
 */
export interface AdminProfile {
  id: string;
  accountType: string;
  role: AdminRole;
  teamId: string | null;
  teamRegistrationId: string | null;
  identifier: string;
}

/** Mirrors backend `com.simulathon.dto.AdminResponseDto`. */
export interface AdminAccount {
  id: string;
  username: string;
  role: AdminRole;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

/** Mirrors backend `com.simulathon.dto.CreateAdminRequest`. */
export interface CreateAdminRequest {
  username: string;
  password: string;
}

/** Mirrors backend `com.simulathon.dto.UpdateAdminStatusRequest`. */
export interface UpdateAdminStatusRequest {
  active: boolean;
}

// ---------------------------------------------------------------------------
// Team Monitoring & Excel Export
// ---------------------------------------------------------------------------

export type TeamSortField =
  | 'TEAM_REGISTRATION_ID'
  | 'TEAM_NAME'
  | 'COLLEGE_NAME'
  | 'CREATED_AT';

/** Mirrors backend `com.simulathon.dto.AdminTeamListResponse.AdminTeamSummaryDto`. */
export interface AdminTeamSummary {
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
  leaderName: string | null;
  leaderEmail: string | null;
  leaderDepartment: string | null;
  memberCount: number;
  round1Status: TeamPhaseEligibilityStatus | null;
  shortlistedForRound2: boolean;
  registeredAt: string;
}

/** Mirrors backend `com.simulathon.dto.AdminTeamListResponse`. */
export interface AdminTeamListResponse {
  totalRegisteredTeams: number;
  totalParticipants: number;
  totalColleges: number;
  availableColleges: string[];
  filteredTeamsCount: number;
  page: number;
  size: number;
  totalPages: number;
  teams: AdminTeamSummary[];
}

/** Mirrors backend `com.simulathon.dto.AdminTeamDetailResponse.AdminTeamMemberDto`. */
export interface AdminTeamMember {
  participantId: string;
  fullName: string;
  email: string;
  phone: string;
  department: string;
  role: ParticipantRole;
  createdAt: string;
}

/** Mirrors backend `com.simulathon.dto.AdminTeamDetailResponse.AdminTeamPhaseSummaryDto`. */
export interface AdminTeamPhaseSummary {
  phaseCode: PhaseCode;
  phaseTitle: string;
  eligibilityStatus: TeamPhaseEligibilityStatus;
  shortlistedForNextRound: boolean;
  evaluationScore: number | null;
  adminRemarks: string | null;
  decidedAt: string | null;
}

/** Mirrors backend `com.simulathon.dto.AdminTeamDetailResponse`. */
export interface AdminTeamDetailResponse {
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
  memberCount: number;
  registeredAt: string;
  updatedAt: string;
  leader: AdminTeamMember | null;
  members: AdminTeamMember[];
  phaseStatuses: AdminTeamPhaseSummary[];
}

// ---------------------------------------------------------------------------
// Competition Phase Management
// ---------------------------------------------------------------------------

/** Mirrors backend `com.simulathon.dto.AdminPhaseUpsertRequest.Response`. */
export interface CompetitionPhase {
  id: string;
  phaseCode: PhaseCode;
  displayOrder: number;
  title: string;
  description: string | null;
  instructions: string | null;
  timezone: string;
  startAt: string | null;
  endAt: string | null;
  status: PhaseStatus;
  enabled: boolean;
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
  createdAt: string;
  updatedAt: string;
}

/** Mirrors backend `com.simulathon.dto.AdminPhaseUpsertRequest`. */
export interface AdminPhaseUpsertRequest {
  title: string;
  description?: string | null;
  instructions?: string | null;
  timezone?: string | null;
  startAt?: string | null;
  endAt?: string | null;
  status: PhaseStatus;
  enabled?: boolean | null;
  problemStatementTitle?: string | null;
  problemStatementContent?: string | null;
  problemStatementPublishedAt?: string | null;
  submissionOpenAt?: string | null;
  submissionDeadlineAt?: string | null;
  eventDate?: string | null;
  reportingTime?: string | null;
  eventStartTime?: string | null;
  eventEndTime?: string | null;
  venue?: string | null;
}

// ---------------------------------------------------------------------------
// Quiz Management & Questions
// ---------------------------------------------------------------------------

/** Mirrors backend `com.simulathon.dto.AdminQuizResponse`. */
export interface AdminQuiz {
  id: string;
  phaseId: string;
  phaseCode: PhaseCode;
  phaseTitle: string;
  title: string;
  description: string | null;
  instructions: string | null;
  status: QuizStatus;
  durationMinutes: number;
  openAt: string;
  closeAt: string;
  totalMarks: number;
  defaultMarksPerQuestion: number;
  qualifyingMark: number;
  negativeMarkingEnabled: boolean;
  defaultNegativeMarks: number;
  maxAttempts: number;
  randomizeQuestions: boolean;
  randomizeOptions: boolean;
  zeroForUnanswered: boolean;
  resultsVisibleImmediately: boolean;
  resultsPublished: boolean;
  resultsPublishedAt: string | null;
  activeQuestionCount: number;
  attemptCount: number;
  createdAt: string;
  updatedAt: string;
  fullscreenRequired: boolean;
  tabSwitchWarningsEnabled: boolean;
  maxPermittedViolations: number;
  violationResponsePolicy: ExamViolationPolicy;
}

/** Mirrors backend `com.simulathon.dto.AdminQuizCreateRequest`. */
export interface AdminQuizCreateRequest {
  phaseId?: string | null;
  phaseCode?: PhaseCode | null;
  title: string;
  description?: string | null;
  instructions?: string | null;
  status?: QuizStatus | null;
  durationMinutes: number;
  openAt: string;
  closeAt: string;
  totalMarks: number;
  defaultMarksPerQuestion: number;
  qualifyingMark?: number | null;
  negativeMarkingEnabled?: boolean | null;
  defaultNegativeMarks?: number | null;
  maxAttempts?: number | null;
  randomizeQuestions?: boolean | null;
  randomizeOptions?: boolean | null;
  zeroForUnanswered?: boolean | null;
  resultsVisibleImmediately?: boolean | null;
  fullscreenRequired?: boolean | null;
  tabSwitchWarningsEnabled?: boolean | null;
  maxPermittedViolations?: number | null;
  violationResponsePolicy?: ExamViolationPolicy | null;
}

/** Mirrors backend `com.simulathon.dto.AdminQuizUpdateRequest`. */
export interface AdminQuizUpdateRequest {
  title: string;
  description?: string | null;
  instructions?: string | null;
  status: QuizStatus;
  durationMinutes: number;
  openAt: string;
  closeAt: string;
  totalMarks: number;
  defaultMarksPerQuestion: number;
  qualifyingMark: number;
  negativeMarkingEnabled: boolean;
  defaultNegativeMarks: number;
  maxAttempts: number;
  randomizeQuestions: boolean;
  randomizeOptions: boolean;
  zeroForUnanswered: boolean;
  resultsVisibleImmediately: boolean;
  resultsPublished?: boolean | null;
  fullscreenRequired?: boolean | null;
  tabSwitchWarningsEnabled?: boolean | null;
  maxPermittedViolations?: number | null;
  violationResponsePolicy?: ExamViolationPolicy | null;
}

/** Mirrors backend `com.simulathon.dto.AdminQuizQuestionResponse.AdminQuizOptionDto`. */
export interface AdminQuizOption {
  id: string;
  optionLabel: OptionLabel;
  optionOrder: number;
  optionText: string;
  correct: boolean;
}

/** Mirrors backend `com.simulathon.dto.AdminQuizQuestionResponse`. */
export interface AdminQuizQuestion {
  id: string;
  quizId: string;
  importId: string | null;
  questionOrder: number;
  category: string | null;
  questionType: QuestionType;
  questionText: string;
  marks: number;
  negativeMarks: number;
  explanation: string | null;
  active: boolean;
  options: AdminQuizOption[];
  createdAt: string;
  updatedAt: string;
}

// ---------------------------------------------------------------------------
// Excel Question Import
// ---------------------------------------------------------------------------

/** Mirrors backend `com.simulathon.dto.QuizImportPreviewResponse.ValidationErrorDto`. */
export interface QuizImportValidationError {
  rowNumber: number;
  field: string;
  message: string;
}

/** Mirrors backend `com.simulathon.dto.QuizImportPreviewResponse.PreviewRowDto`. */
export interface QuizImportPreviewRow {
  rowNumber: number;
  questionText: string;
  optionA: string;
  optionB: string;
  optionC: string;
  optionD: string;
  correctOption: OptionLabel;
  marks: number;
  negativeMarks: number;
  category: string | null;
}

/** Mirrors backend `com.simulathon.dto.QuizImportPreviewResponse`. */
export interface QuizImportPreviewResponse {
  importId: string;
  quizId: string;
  originalFilename: string;
  fileSizeBytes: number;
  fileSha256: string;
  status: QuizImportStatus;
  readyToConfirm: boolean;
  totalRows: number;
  validRows: number;
  invalidRows: number;
  errors: QuizImportValidationError[];
  previewRows: QuizImportPreviewRow[];
  createdAt: string;
}

/** Mirrors backend `com.simulathon.dto.QuizImportSummaryResponse`. */
export interface QuizImportSummaryResponse {
  id: string;
  quizId: string;
  originalFilename: string;
  fileSizeBytes: number;
  fileSha256: string;
  status: QuizImportStatus;
  totalRows: number;
  validRows: number;
  invalidRows: number;
  importedCount: number;
  uploadedByUsername: string;
  confirmedByUsername: string | null;
  confirmedAt: string | null;
  createdAt: string;
  errors: QuizImportValidationError[];
}

// ---------------------------------------------------------------------------
// Leaderboard, Team Attempt Review & Shortlisting
// ---------------------------------------------------------------------------

/** Mirrors backend `com.simulathon.dto.AdminQuizLeaderboardResponse.LeaderboardEntryDto`. */
export interface AdminQuizLeaderboardEntry {
  rank: number;
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
  totalRegisteredMembers: number;
  attemptedMembersCount: number;
  completedAttemptsCount: number;
  absentMembersCount: number;
  totalScoreSum: number;
  teamAverageScore: number;
  qualifyingMark: number;
  meetsQualifyingMark: boolean;
  round1Status: TeamPhaseEligibilityStatus;
  shortlistedForRound2: boolean;
  round2EligibilityStatus: TeamPhaseEligibilityStatus;
}

export type LeaderboardSortField =
  | 'RANK'
  | 'TEAM_AVERAGE_SCORE'
  | 'TEAM_NAME'
  | 'TEAM_REGISTRATION_ID'
  | 'COMPLETED_ATTEMPTS';

export type LeaderboardQualificationFilter = 'ALL' | 'MEETS_QUALIFYING' | 'BELOW_QUALIFYING';

export type LeaderboardShortlistFilter = 'ALL' | 'SHORTLISTED' | 'REJECTED' | 'PENDING_REVIEW';

/** Mirrors backend `com.simulathon.dto.AdminQuizLeaderboardResponse`. */
export interface AdminQuizLeaderboardResponse {
  quizId: string;
  quizTitle: string;
  phaseCode: PhaseCode;
  qualifyingMark: number;
  page: number;
  size: number;
  totalTeams: number;
  totalPages: number;
  entries: AdminQuizLeaderboardEntry[];
  availableColleges: string[];
  qualifiedTeamsCount: number;
  shortlistedTeamsCount: number;
  rejectedTeamsCount: number;
  pendingReviewTeamsCount: number;
}

/** Mirrors backend `com.simulathon.dto.AdminTeamAttemptReviewResponse.SecurityEventDto`. */
export interface AdminAttemptSecurityEvent {
  eventId: string;
  eventType: QuizAttemptEventType;
  severity: QuizEventSeverity;
  eventDetails: string | null;
  occurredAt: string;
}

/** Mirrors backend `com.simulathon.dto.AdminTeamAttemptReviewResponse.AttemptDetailDto`. */
export interface AdminAttemptDetail {
  attemptId: string;
  attemptNumber: number;
  status: QuizAttemptStatus;
  startedAt: string;
  deadlineAt: string;
  submittedAt: string | null;
  autoSubmitted: boolean;
  answeredCount: number;
  totalQuestions: number;
  score: number | null;
  maxPossibleScore: number | null;
  usedInTeamScore: boolean;
  suspiciousEventCount: number;
  tabSwitchCount: number;
  fullscreenExitCount: number;
  flaggedForReview: boolean;
  reviewFlagReason: string | null;
  securityEvents: AdminAttemptSecurityEvent[];
}

/** Mirrors backend `com.simulathon.dto.AdminTeamAttemptReviewResponse.MemberAttemptDto`. */
export interface AdminTeamMemberAttempt {
  participantId: string;
  fullName: string;
  email: string;
  department: string;
  role: ParticipantRole;
  attemptStatus: 'NOT_STARTED' | QuizAttemptStatus;
  countedAttemptId: string | null;
  countedAttemptNumber: number | null;
  individualScore: number;
  attempts: AdminAttemptDetail[];
  totalSecurityEvents: number;
  tabSwitchCount: number;
  fullscreenExitCount: number;
  flaggedForReview: boolean;
}

/** Mirrors backend `com.simulathon.dto.AdminTeamAttemptReviewResponse`. */
export interface AdminTeamAttemptReviewResponse {
  quizId: string;
  quizTitle: string;
  phaseCode: PhaseCode;
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
  totalRegisteredMembers: number;
  attemptedMembersCount: number;
  completedAttemptsCount: number;
  absentMembersCount: number;
  totalScoreSum: number;
  teamAverageScore: number;
  qualifyingMark: number;
  meetsQualifyingMark: boolean;
  round1Status: TeamPhaseEligibilityStatus;
  shortlistedForRound2: boolean;
  members: AdminTeamMemberAttempt[];
  totalSecurityEvents: number;
  flaggedAttemptsCount: number;
  hasFlaggedAttempts: boolean;
}

/** Mirrors backend `com.simulathon.dto.AdminShortlistDecisionRequest`. */
export interface AdminShortlistDecisionRequest {
  decision: ManualShortlistDecision;
  remarks?: string | null;
  quizId?: string | null;
}

/** Mirrors backend `com.simulathon.dto.AdminShortlistDecisionResponse.PhaseStatusDto`. */
export interface ShortlistPhaseStatus {
  phaseId: string;
  phaseCode: PhaseCode;
  eligibilityStatus: TeamPhaseEligibilityStatus;
  shortlistedForNextRound: boolean;
  evaluationScore: number | null;
  adminRemarks: string | null;
  decidedAt: string | null;
}

/** Mirrors backend `com.simulathon.dto.AdminShortlistDecisionResponse`. */
export interface AdminShortlistDecisionResponse {
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  decision: ShortlistDecisionType;
  previousStatus: TeamPhaseEligibilityStatus;
  referenceScore: number | null;
  qualifyingThresholdSnapshot: number | null;
  remarks: string | null;
  decidedByAdminUsername: string;
  decidedAt: string;
  sourcePhaseStatus: ShortlistPhaseStatus;
  targetPhaseStatus: ShortlistPhaseStatus;
}

/** Mirrors backend `com.simulathon.dto.AdminShortlistHistoryEntryDto`. */
export interface AdminShortlistHistoryEntry {
  decisionId: string;
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  sourcePhaseCode: PhaseCode;
  targetPhaseCode: PhaseCode;
  decision: ShortlistDecisionType;
  previousStatus: TeamPhaseEligibilityStatus;
  newStatus: TeamPhaseEligibilityStatus;
  referenceScore: number | null;
  qualifyingThresholdSnapshot: number | null;
  remarks: string | null;
  decidedByAdminId: string;
  decidedByAdminUsername: string;
  decidedAt: string;
}
