package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.PhaseSubmissionStatus;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record Round2ParticipantWorkspaceResponse(
    PhaseCode phaseCode,
    String phaseTitle,
    String phaseDescription,
    String instructions,
    String problemStatementTitle,
    String problemStatementContent,
    OffsetDateTime problemStatementPublishedAt,
    String timezone,
    PhaseStatus phaseStatus,
    boolean phaseEnabled,
    OffsetDateTime submissionOpenAt,
    OffsetDateTime submissionDeadlineAt,
    OffsetDateTime serverTime,
    UUID teamId,
    String teamRegistrationId,
    String teamName,
    String collegeName,
    String teamLeaderName,
    String teamLeaderEmail,
    boolean isTeamLeader,
    TeamPhaseEligibilityStatus round2EligibilityStatus,
    String round1ShortlistDecision,
    OffsetDateTime shortlistedAt,
    String round3ShortlistDecision,
    boolean shortlistedForRound3,
    Round2PolicyDto policy,
    SubmissionStateDto submission
) {
    public record SubmissionStateDto(
        UUID id,
        String title,
        String summary,
        String notes,
        String deliverableUrl,
        PhaseSubmissionStatus status,
        OffsetDateTime submittedAt,
        OffsetDateTime updatedAt,
        String lastModifiedByName,
        String submittedByName,
        int activeFileCount,
        int uploadedFileCount,
        int remainingFileSlots,
        boolean canEditDraft,
        boolean canUploadFiles,
        boolean canRemoveFiles,
        boolean canReplaceFiles,
        boolean canFinalize,
        String lockReason,
        List<Round2SubmissionFileDto> files
    ) {
    }
}
