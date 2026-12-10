package com.simulathon.dto;

import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseSubmissionStatus;
import com.simulathon.entity.SubmissionFileUploadStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminRound2TeamDetailResponse(
    UUID teamId,
    String teamRegistrationId,
    String teamName,
    String collegeName,
    int memberCount,
    List<TeamMemberDto> members,
    TeamMemberDto leader,
    TeamPhaseEligibilityStatus round2EligibilityStatus,
    TeamPhaseEligibilityStatus round3EligibilityStatus,
    boolean shortlistedForRound3,
    UUID submissionId,
    String submissionTitle,
    String submissionSummary,
    String submissionNotes,
    String deliverableUrl,
    PhaseSubmissionStatus submissionStatus,
    OffsetDateTime submittedAt,
    OffsetDateTime submissionUpdatedAt,
    String submittedByName,
    String lastModifiedByName,
    BigDecimal evaluationScore,
    boolean evaluationFinalized,
    Integer evaluationCriteriaVersion,
    String evaluationRemarks,
    String evaluatedByAdminUsername,
    OffsetDateTime evaluatedAt,
    List<AdminRound2FileDto> files,
    EvaluationCriteriaVersionDto activeCriteria,
    SubmissionEvaluationDto currentDraftEvaluation,
    List<SubmissionEvaluationDto> evaluationHistory,
    List<AdminShortlistHistoryEntryDto> round3ShortlistHistory
) {
    public record TeamMemberDto(
        UUID participantId,
        String fullName,
        String email,
        String phone,
        String department,
        ParticipantRole role
    ) {
    }

    public record AdminRound2FileDto(
        UUID id,
        String originalFilename,
        String sanitizedFilename,
        String fileExtension,
        String declaredMimeType,
        String detectedMimeType,
        long expectedSizeBytes,
        Long uploadedSizeBytes,
        /**
         * Untrusted client-supplied SHA-256 metadata captured at initiation time; check {@code clientChecksumVerified}.
         */
        String sha256Checksum,
        boolean clientChecksumVerified,
        SubmissionFileUploadStatus uploadStatus,
        String driveFileId,
        String driveMd5Checksum,
        String uploadedByParticipantName,
        OffsetDateTime uploadInitializedAt,
        OffsetDateTime uploadedAt,
        boolean previewable
    ) {
    }
}
