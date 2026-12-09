package com.simulathon.dto;

import com.simulathon.entity.TeamPhaseEligibilityStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminTeamListResponse(
    long totalRegisteredTeams,
    long totalParticipants,
    long totalColleges,
    List<String> availableColleges,
    long filteredTeamsCount,
    int page,
    int size,
    int totalPages,
    List<AdminTeamSummaryDto> teams
) {
    public record AdminTeamSummaryDto(
        UUID teamId,
        String teamRegistrationId,
        String teamName,
        String collegeName,
        String leaderName,
        String leaderEmail,
        String leaderDepartment,
        int memberCount,
        TeamPhaseEligibilityStatus round1Status,
        boolean shortlistedForRound2,
        OffsetDateTime registeredAt
    ) {
    }
}
