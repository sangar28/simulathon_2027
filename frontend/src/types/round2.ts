import type {
  AdminShortlistHistoryEntry,
  PhaseCode,
  PhaseStatus,
  TeamPhaseEligibilityStatus,
} from './admin';

export type PhaseSubmissionStatus = 'DRAFT' | 'SUBMITTED' | 'UNDER_REVIEW' | 'EVALUATED';

export type SubmissionFileUploadStatus =
  | 'PENDING_UPLOAD'
  | 'UPLOADING'
  | 'UPLOADED'
  | 'FAILED'
  | 'CANCELLED'
  | 'DELETED'
  | 'REPLACED';

export type EvaluationStatus = 'DRAFT' | 'FINALIZED';

export interface Round2Policy {
  id: string;
  phaseCode: PhaseCode;
  maxFileSizeBytes: number;
  maxFilesPerTeam: number;
  allowedExtensions: string[];
  allowedMimeTypes: string[];
  uploadsEnabled: boolean;
  allowFileRemoval: boolean;
  allowFileReplacement: boolean;
  prescribedTemplateName: string | null;
  prescribedTemplateUrl: string | null;
  updatedAt: string;
}

export interface UpdateRound2PolicyRequest {
  maxFileSizeBytes: number;
  maxFilesPerTeam: number;
  allowedExtensions: string[];
  allowedMimeTypes: string[];
  uploadsEnabled: boolean;
  allowFileRemoval: boolean;
  allowFileReplacement: boolean;
  prescribedTemplateName?: string | null;
  prescribedTemplateUrl?: string | null;
}

export interface Round2SubmissionFile {
  id: string;
  originalFilename: string;
  sanitizedFilename: string;
  fileExtension: string;
  declaredMimeType: string | null;
  detectedMimeType: string | null;
  expectedSizeBytes: number;
  uploadedSizeBytes: number | null;
  sha256Checksum: string | null;
  clientChecksumVerified: boolean;
  uploadStatus: SubmissionFileUploadStatus;
  replacesFileId: string | null;
  replacedByFileId: string | null;
  failureReason: string | null;
  uploadedByParticipantName: string;
  uploadInitializedAt: string;
  uploadedAt: string | null;
  previewable: boolean;
}

export interface Round2SubmissionState {
  id: string | null;
  title: string;
  summary: string | null;
  notes: string | null;
  deliverableUrl: string | null;
  status: PhaseSubmissionStatus;
  submittedAt: string | null;
  updatedAt: string | null;
  lastModifiedByName: string | null;
  submittedByName: string | null;
  activeFileCount: number;
  uploadedFileCount: number;
  remainingFileSlots: number;
  canEditDraft: boolean;
  canUploadFiles: boolean;
  canRemoveFiles: boolean;
  canReplaceFiles: boolean;
  canFinalize: boolean;
  lockReason: string | null;
  files: Round2SubmissionFile[];
}

export interface Round2ParticipantWorkspace {
  phaseCode: PhaseCode;
  phaseTitle: string;
  phaseDescription: string | null;
  instructions: string | null;
  problemStatementTitle: string | null;
  problemStatementContent: string | null;
  problemStatementPublishedAt: string | null;
  timezone: string;
  phaseStatus: PhaseStatus;
  phaseEnabled: boolean;
  submissionOpenAt: string | null;
  submissionDeadlineAt: string | null;
  serverTime: string;
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
  teamLeaderName: string;
  teamLeaderEmail: string;
  isTeamLeader: boolean;
  round2EligibilityStatus: TeamPhaseEligibilityStatus;
  round1ShortlistDecision: string;
  shortlistedAt: string | null;
  round3ShortlistDecision: string;
  shortlistedForRound3: boolean;
  policy: Round2Policy;
  submission: Round2SubmissionState;
}

export interface SaveRound2DraftRequest {
  title: string;
  summary?: string | null;
  notes?: string | null;
  deliverableUrl?: string | null;
}

export interface InitiateRound2UploadRequest {
  filename: string;
  expectedSizeBytes: number;
  declaredMimeType?: string | null;
  sha256Checksum?: string | null;
  replacesFileId?: string | null;
  idempotencyKey?: string | null;
}

export interface InitiateRound2UploadResponse {
  file: Round2SubmissionFile;
  chunkSizeBytes: number;
  confirmedBytes: number;
  activeFileCount: number;
  remainingFileSlots: number;
}

export interface UploadChunkResponse {
  file: Round2SubmissionFile;
  confirmedBytes: number;
  driveUploadCompleted: boolean;
  chunkSizeBytes: number;
}

export interface EvaluationCriterionItem {
  id: string;
  displayOrder: number;
  name: string;
  description: string | null;
  weightPercent: number;
  maxScore: number;
}

export interface EvaluationCriteriaVersion {
  id: string;
  versionNumber: number;
  active: boolean;
  proposedDefault: boolean;
  totalWeight: number;
  notes: string | null;
  createdByAdminUsername: string;
  createdAt: string;
  items: EvaluationCriterionItem[];
}

export interface UpdateEvaluationCriteriaRequest {
  notes?: string | null;
  items: Array<{
    name: string;
    description?: string | null;
    weightPercent: number;
    maxScore: number;
  }>;
}

export interface CriterionScoreSnapshot {
  criterionItemId: string;
  criterionName: string;
  weightPercent: number;
  maxScore: number;
  awardedScore: number;
  weightedContribution: number;
  comment: string | null;
}

export interface SubmissionEvaluation {
  id: string;
  criteriaVersionId: string;
  criteriaVersionNumber: number;
  evaluationStatus: EvaluationStatus;
  totalWeightedScore: number;
  remarks: string | null;
  evaluatedByAdminUsername: string;
  finalizedAt: string | null;
  createdAt: string;
  updatedAt: string;
  criterionScores: CriterionScoreSnapshot[];
}

export interface SaveEvaluationRequest {
  criteriaVersionId: string;
  scores: Array<{
    criterionItemId: string;
    awardedScore: number;
    comment?: string | null;
  }>;
  remarks?: string | null;
  finalizeEvaluation: boolean;
}

export interface AdminRound2TeamSummary {
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
  teamLeaderName: string;
  teamLeaderEmail: string;
  teamLeaderPhone: string;
  memberCount: number;
  submissionId: string | null;
  submissionTitle: string | null;
  submissionStatus: PhaseSubmissionStatus | null;
  uploadedFileCount: number;
  submittedAt: string | null;
  evaluationScore: number | null;
  evaluationFinalized: boolean;
  round2Status: TeamPhaseEligibilityStatus;
  shortlistedForRound3: boolean;
  round3Status: TeamPhaseEligibilityStatus;
}

export interface AdminRound2TeamListResponse {
  totalEligibleTeams: number;
  submittedCount: number;
  draftCount: number;
  notStartedCount: number;
  evaluatedCount: number;
  shortlistedForRound3Count: number;
  rejectedForRound3Count: number;
  filteredCount: number;
  page: number;
  size: number;
  totalPages: number;
  availableColleges: string[];
  teams: AdminRound2TeamSummary[];
}

export interface AdminRound2TeamMember {
  participantId: string;
  fullName: string;
  email: string;
  phone: string;
  department: string;
  role: 'LEADER' | 'MEMBER';
}

export interface AdminRound2File {
  id: string;
  originalFilename: string;
  sanitizedFilename: string;
  fileExtension: string;
  declaredMimeType: string | null;
  detectedMimeType: string | null;
  expectedSizeBytes: number;
  uploadedSizeBytes: number | null;
  sha256Checksum: string | null;
  clientChecksumVerified: boolean;
  uploadStatus: SubmissionFileUploadStatus;
  driveFileId: string | null;
  driveMd5Checksum: string | null;
  uploadedByParticipantName: string;
  uploadInitializedAt: string;
  uploadedAt: string | null;
  previewable: boolean;
}

export interface AdminRound2TeamDetail {
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
  memberCount: number;
  members: AdminRound2TeamMember[];
  leader: AdminRound2TeamMember | null;
  round2EligibilityStatus: TeamPhaseEligibilityStatus;
  round3EligibilityStatus: TeamPhaseEligibilityStatus;
  shortlistedForRound3: boolean;
  submissionId: string | null;
  submissionTitle: string | null;
  submissionSummary: string | null;
  submissionNotes: string | null;
  deliverableUrl: string | null;
  submissionStatus: PhaseSubmissionStatus | null;
  submittedAt: string | null;
  submissionUpdatedAt: string | null;
  submittedByName: string | null;
  lastModifiedByName: string | null;
  evaluationScore: number | null;
  evaluationFinalized: boolean;
  evaluationCriteriaVersion: number | null;
  evaluationRemarks: string | null;
  evaluatedByAdminUsername: string | null;
  evaluatedAt: string | null;
  files: AdminRound2File[];
  activeCriteria: EvaluationCriteriaVersion;
  currentDraftEvaluation: SubmissionEvaluation | null;
  evaluationHistory: SubmissionEvaluation[];
  round3ShortlistHistory: AdminShortlistHistoryEntry[];
}
