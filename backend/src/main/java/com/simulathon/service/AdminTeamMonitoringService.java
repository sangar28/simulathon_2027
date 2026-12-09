package com.simulathon.service;

import com.simulathon.dto.AdminTeamDetailResponse;
import com.simulathon.dto.AdminTeamDetailResponse.AdminTeamMemberDto;
import com.simulathon.dto.AdminTeamDetailResponse.AdminTeamPhaseSummaryDto;
import com.simulathon.dto.AdminTeamListResponse;
import com.simulathon.dto.AdminTeamListResponse.AdminTeamSummaryDto;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provides authenticated admin team directory listing, detailed team roster inspection,
 * and Apache POI `.xlsx` registration exports using live database records.
 */
@Service
public class AdminTeamMonitoringService {

    public static final int MAX_PAGE_SIZE = 200;
    public static final String EXPORT_FILENAME = "thiran-2027-registered-teams.xlsx";
    public static final String FILTERED_EXPORT_FILENAME = "thiran-2027-registered-teams-filtered.xlsx";

    private static final int MAX_FILTER_LENGTH = 200;
    private static final DateTimeFormatter EXPORT_TIME_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private static final List<String> EXPORT_HEADERS = List.of(
        "Team Registration ID",
        "Team Name",
        "College Name",
        "Registered At (UTC)",
        "Team Size",
        "Team Leader Name",
        "Team Leader Email",
        "Round 1 Status",
        "Round 2 Shortlisted",
        "Member Role",
        "Member Name",
        "Member Email",
        "Member Phone",
        "Member Department"
    );

    private static final int[] EXPORT_COLUMN_WIDTHS = {
        20 * 256,
        28 * 256,
        34 * 256,
        22 * 256,
        12 * 256,
        26 * 256,
        30 * 256,
        18 * 256,
        20 * 256,
        14 * 256,
        26 * 256,
        30 * 256,
        18 * 256,
        26 * 256
    };

    public enum TeamSortField {
        TEAM_REGISTRATION_ID,
        TEAM_NAME,
        COLLEGE_NAME,
        CREATED_AT
    }

    private final TeamRepository teamRepository;
    private final ParticipantRepository participantRepository;
    private final TeamPhaseStatusRepository teamPhaseStatusRepository;

    public AdminTeamMonitoringService(
        TeamRepository teamRepository,
        ParticipantRepository participantRepository,
        TeamPhaseStatusRepository teamPhaseStatusRepository
    ) {
        this.teamRepository = teamRepository;
        this.participantRepository = participantRepository;
        this.teamPhaseStatusRepository = teamPhaseStatusRepository;
    }

    @Transactional(readOnly = true)
    public AdminTeamListResponse listTeams(
        String search,
        String college,
        String sortBy,
        String sortDir,
        int page,
        int size
    ) {
        if (page < 0) {
            throw new QuizDomainException("Page index must not be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new QuizDomainException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }

        String normalizedSearch = normalizeFilter(search, "search");
        String normalizedCollege = normalizeFilter(college, "college");
        TeamSortField resolvedSortField = parseSortField(sortBy);
        boolean ascending = parseSortAscending(sortDir);

        TeamSnapshot snapshot = loadTeamSnapshot();
        List<Team> filtered = filterAndSortTeams(
            snapshot.allTeams(),
            normalizedSearch,
            normalizedCollege,
            resolvedSortField,
            ascending
        );

        long filteredCount = filtered.size();
        int totalPages = filteredCount == 0 ? 0 : (int) Math.ceil((double) filteredCount / size);
        int fromIdx = Math.min(page * size, filtered.size());
        int toIdx = Math.min(fromIdx + size, filtered.size());

        List<AdminTeamSummaryDto> pageDtos = filtered.subList(fromIdx, toIdx).stream()
            .map(team -> toTeamSummaryDto(
                team,
                snapshot.participantsByTeam().getOrDefault(team.getId(), List.of()),
                snapshot.phaseStatusesByTeam().getOrDefault(team.getId(), List.of())
            ))
            .toList();

        return new AdminTeamListResponse(
            snapshot.allTeams().size(),
            snapshot.totalParticipants(),
            snapshot.availableColleges().size(),
            snapshot.availableColleges(),
            filteredCount,
            page,
            size,
            totalPages,
            pageDtos
        );
    }

    @Transactional(readOnly = true)
    public AdminTeamDetailResponse getTeamDetail(UUID teamId) {
        Team team = teamRepository.findById(teamId)
            .orElseThrow(() -> new ResourceNotFoundException("Registered team not found"));

        List<Participant> participants = sortRoster(
            participantRepository.findByTeamIdOrderByRoleAscFullNameAsc(teamId)
        );
        List<TeamPhaseStatus> phaseStatuses =
            teamPhaseStatusRepository.findByTeamIdOrderByPhaseDisplayOrderAsc(teamId);

        List<AdminTeamMemberDto> memberDtos = participants.stream()
            .map(this::toMemberDto)
            .toList();
        AdminTeamMemberDto leaderDto = memberDtos.stream()
            .filter(m -> m.role() == ParticipantRole.LEADER)
            .findFirst()
            .orElse(null);

        List<AdminTeamPhaseSummaryDto> phaseDtos = phaseStatuses.stream()
            .map(status -> new AdminTeamPhaseSummaryDto(
                status.getPhase().getPhaseCode(),
                status.getPhase().getTitle(),
                status.getEligibilityStatus(),
                status.isShortlistedForNextRound(),
                status.getEvaluationScore(),
                status.getAdminRemarks(),
                status.getDecidedAt()
            ))
            .toList();

        return new AdminTeamDetailResponse(
            team.getId(),
            team.getTeamRegistrationId(),
            team.getTeamName(),
            team.getCollegeName(),
            memberDtos.size(),
            team.getCreatedAt(),
            team.getUpdatedAt(),
            leaderDto,
            memberDtos,
            phaseDtos
        );
    }

    @Transactional(readOnly = true)
    public ExportWorkbookResult exportTeamsWorkbook(
        String search,
        String college,
        String sortBy,
        String sortDir
    ) {
        String normalizedSearch = normalizeFilter(search, "search");
        String normalizedCollege = normalizeFilter(college, "college");
        TeamSortField resolvedSortField = parseSortField(sortBy);
        boolean ascending = parseSortAscending(sortDir);

        TeamSnapshot snapshot = loadTeamSnapshot();
        List<Team> filtered = filterAndSortTeams(
            snapshot.allTeams(),
            normalizedSearch,
            normalizedCollege,
            resolvedSortField,
            ascending
        );

        boolean hasFilters = normalizedSearch != null || normalizedCollege != null;
        String filename = hasFilters ? FILTERED_EXPORT_FILENAME : EXPORT_FILENAME;

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Registered Teams");
            CellStyle headerStyle = createHeaderStyle(workbook);

            Row headerRow = sheet.createRow(0);
            for (int col = 0; col < EXPORT_HEADERS.size(); col++) {
                Cell cell = headerRow.createCell(col);
                cell.setCellValue(EXPORT_HEADERS.get(col));
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(col, EXPORT_COLUMN_WIDTHS[col]);
            }
            sheet.createFreezePane(0, 1);

            int rowIdx = 1;
            for (Team team : filtered) {
                List<Participant> roster = sortRoster(
                    snapshot.participantsByTeam().getOrDefault(team.getId(), List.of())
                );
                List<TeamPhaseStatus> statuses =
                    snapshot.phaseStatusesByTeam().getOrDefault(team.getId(), List.of());
                TeamPhaseStatus round1 = findPhaseStatus(statuses, PhaseCode.ROUND_1);
                String round1StatusLabel = round1 != null
                    ? round1.getEligibilityStatus().name()
                    : "NOT_ASSIGNED";
                String round2Shortlisted = round1 != null && round1.isShortlistedForNextRound()
                    ? "Yes"
                    : "No";

                Participant leader = roster.stream()
                    .filter(p -> p.getRole() == ParticipantRole.LEADER)
                    .findFirst()
                    .orElse(null);

                String registeredAtUtc = team.getCreatedAt() != null
                    ? EXPORT_TIME_FORMATTER.format(team.getCreatedAt())
                    : "";

                if (roster.isEmpty()) {
                    Row row = sheet.createRow(rowIdx++);
                    writeTeamColumns(
                        row,
                        team,
                        registeredAtUtc,
                        0,
                        leader,
                        round1StatusLabel,
                        round2Shortlisted
                    );
                    continue;
                }

                for (Participant member : roster) {
                    Row row = sheet.createRow(rowIdx++);
                    writeTeamColumns(
                        row,
                        team,
                        registeredAtUtc,
                        roster.size(),
                        leader,
                        round1StatusLabel,
                        round2Shortlisted
                    );
                    row.createCell(9).setCellValue(member.getRole().name());
                    row.createCell(10).setCellValue(safeCellString(member.getFullName()));
                    row.createCell(11).setCellValue(safeCellString(member.getEmail()));
                    row.createCell(12).setCellValue(safeCellString(member.getPhone()));
                    row.createCell(13).setCellValue(safeCellString(member.getDepartment()));
                }
            }

            int lastRowIdx = Math.max(0, rowIdx - 1);
            sheet.setAutoFilter(new CellRangeAddress(0, lastRowIdx, 0, EXPORT_HEADERS.size() - 1));

            workbook.write(output);
            return new ExportWorkbookResult(output.toByteArray(), filename);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate registered teams Excel export", ex);
        }
    }

    private void writeTeamColumns(
        Row row,
        Team team,
        String registeredAtUtc,
        int teamSize,
        Participant leader,
        String round1StatusLabel,
        String round2Shortlisted
    ) {
        row.createCell(0).setCellValue(safeCellString(team.getTeamRegistrationId()));
        row.createCell(1).setCellValue(safeCellString(team.getTeamName()));
        row.createCell(2).setCellValue(safeCellString(team.getCollegeName()));
        row.createCell(3).setCellValue(registeredAtUtc);
        row.createCell(4).setCellValue(teamSize);
        row.createCell(5).setCellValue(leader != null ? safeCellString(leader.getFullName()) : "");
        row.createCell(6).setCellValue(leader != null ? safeCellString(leader.getEmail()) : "");
        row.createCell(7).setCellValue(round1StatusLabel);
        row.createCell(8).setCellValue(round2Shortlisted);
    }

    private TeamSnapshot loadTeamSnapshot() {
        List<Team> allTeams = teamRepository.findAllByOrderByTeamRegistrationIdAsc();
        List<Participant> allParticipants = participantRepository.findAllByOrderByRoleAscFullNameAsc();
        List<TeamPhaseStatus> allPhaseStatuses = teamPhaseStatusRepository.findAllByOrderByPhaseDisplayOrderAsc();

        Map<UUID, List<Participant>> participantsByTeam = new HashMap<>();
        for (Participant participant : allParticipants) {
            UUID teamId = participant.getTeam().getId();
            participantsByTeam.computeIfAbsent(teamId, unused -> new ArrayList<>()).add(participant);
        }

        Map<UUID, List<TeamPhaseStatus>> phaseStatusesByTeam = new HashMap<>();
        for (TeamPhaseStatus phaseStatus : allPhaseStatuses) {
            UUID teamId = phaseStatus.getTeam().getId();
            phaseStatusesByTeam.computeIfAbsent(teamId, unused -> new ArrayList<>()).add(phaseStatus);
        }

        // Preserve canonical college display casing while deduplicating case-insensitively
        Map<String, String> collegesByLower = new TreeMap<>();
        for (Team team : allTeams) {
            if (team.getCollegeName() != null && !team.getCollegeName().isBlank()) {
                String trimmed = team.getCollegeName().trim();
                collegesByLower.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
            }
        }

        return new TeamSnapshot(
            allTeams,
            allParticipants.size(),
            List.copyOf(collegesByLower.values()),
            participantsByTeam,
            phaseStatusesByTeam
        );
    }

    private List<Team> filterAndSortTeams(
        List<Team> teams,
        String normalizedSearch,
        String normalizedCollege,
        TeamSortField sortField,
        boolean ascending
    ) {
        String searchLower = normalizedSearch != null ? normalizedSearch.toLowerCase(Locale.ROOT) : null;
        String collegeLower = normalizedCollege != null ? normalizedCollege.toLowerCase(Locale.ROOT) : null;

        Comparator<Team> baseComparator = switch (sortField) {
            case TEAM_NAME -> Comparator.comparing(
                (Team t) -> t.getTeamName().toLowerCase(Locale.ROOT)
            );
            case COLLEGE_NAME -> Comparator.comparing(
                (Team t) -> t.getCollegeName().toLowerCase(Locale.ROOT)
            );
            case CREATED_AT -> Comparator.comparing(
                Team::getCreatedAt,
                Comparator.nullsLast(Comparator.naturalOrder())
            );
            case TEAM_REGISTRATION_ID -> Comparator.comparing(
                Team::getTeamRegistrationId,
                String.CASE_INSENSITIVE_ORDER
            );
        };

        if (!ascending) {
            baseComparator = baseComparator.reversed();
        }
        Comparator<Team> fullComparator = baseComparator.thenComparing(
            Team::getTeamRegistrationId,
            String.CASE_INSENSITIVE_ORDER
        );

        return teams.stream()
            .filter(team -> matchesSearch(team, searchLower))
            .filter(team -> matchesCollege(team, collegeLower))
            .sorted(fullComparator)
            .toList();
    }

    private boolean matchesSearch(Team team, String searchLower) {
        if (searchLower == null) {
            return true;
        }
        String regId = team.getTeamRegistrationId() != null
            ? team.getTeamRegistrationId().toLowerCase(Locale.ROOT)
            : "";
        String teamName = team.getTeamName() != null
            ? team.getTeamName().toLowerCase(Locale.ROOT)
            : "";
        return regId.contains(searchLower) || teamName.contains(searchLower);
    }

    private boolean matchesCollege(Team team, String collegeLower) {
        if (collegeLower == null) {
            return true;
        }
        String college = team.getCollegeName() != null
            ? team.getCollegeName().trim().toLowerCase(Locale.ROOT)
            : "";
        return college.equals(collegeLower);
    }

    private AdminTeamSummaryDto toTeamSummaryDto(
        Team team,
        List<Participant> participants,
        List<TeamPhaseStatus> phaseStatuses
    ) {
        List<Participant> sorted = sortRoster(participants);
        Participant leader = sorted.stream()
            .filter(p -> p.getRole() == ParticipantRole.LEADER)
            .findFirst()
            .orElse(null);

        TeamPhaseStatus round1 = findPhaseStatus(phaseStatuses, PhaseCode.ROUND_1);
        TeamPhaseEligibilityStatus round1Status = round1 != null ? round1.getEligibilityStatus() : null;
        boolean shortlistedForRound2 = round1 != null && round1.isShortlistedForNextRound();

        return new AdminTeamSummaryDto(
            team.getId(),
            team.getTeamRegistrationId(),
            team.getTeamName(),
            team.getCollegeName(),
            leader != null ? leader.getFullName() : null,
            leader != null ? leader.getEmail() : null,
            leader != null ? leader.getDepartment() : null,
            sorted.size(),
            round1Status,
            shortlistedForRound2,
            team.getCreatedAt()
        );
    }

    private AdminTeamMemberDto toMemberDto(Participant participant) {
        return new AdminTeamMemberDto(
            participant.getId(),
            participant.getFullName(),
            participant.getEmail(),
            participant.getPhone(),
            participant.getDepartment(),
            participant.getRole(),
            participant.getCreatedAt()
        );
    }

    private List<Participant> sortRoster(List<Participant> participants) {
        if (participants.isEmpty()) {
            return List.of();
        }
        return participants.stream()
            .sorted(Comparator
                .comparing((Participant p) -> p.getRole() == ParticipantRole.LEADER ? 0 : 1)
                .thenComparing(Participant::getFullName, String.CASE_INSENSITIVE_ORDER))
            .collect(Collectors.toList());
    }

    private TeamPhaseStatus findPhaseStatus(List<TeamPhaseStatus> statuses, PhaseCode code) {
        return statuses.stream()
            .filter(s -> s.getPhase() != null && s.getPhase().getPhaseCode() == code)
            .findFirst()
            .orElse(null);
    }

    private String normalizeFilter(String raw, String fieldName) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_FILTER_LENGTH) {
            throw new QuizDomainException(fieldName + " filter must not exceed " + MAX_FILTER_LENGTH + " characters");
        }
        return trimmed;
    }

    private TeamSortField parseSortField(String rawSortBy) {
        if (rawSortBy == null || rawSortBy.isBlank()) {
            return TeamSortField.TEAM_REGISTRATION_ID;
        }
        try {
            return TeamSortField.valueOf(rawSortBy.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new QuizDomainException("Unsupported sortBy value: " + rawSortBy);
        }
    }

    private boolean parseSortAscending(String rawSortDir) {
        if (rawSortDir == null || rawSortDir.isBlank()) {
            return true;
        }
        String normalized = rawSortDir.trim().toUpperCase(Locale.ROOT);
        if ("ASC".equals(normalized)) {
            return true;
        }
        if ("DESC".equals(normalized)) {
            return false;
        }
        throw new QuizDomainException("Unsupported sortDir value: " + rawSortDir);
    }

    private CellStyle createHeaderStyle(XSSFWorkbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());

        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private String safeCellString(String raw) {
        if (raw == null) {
            return "";
        }
        if (!raw.isEmpty()) {
            char first = raw.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                return "'" + raw;
            }
        }
        return raw;
    }

    private record TeamSnapshot(
        List<Team> allTeams,
        long totalParticipants,
        List<String> availableColleges,
        Map<UUID, List<Participant>> participantsByTeam,
        Map<UUID, List<TeamPhaseStatus>> phaseStatusesByTeam
    ) {
    }

    public record ExportWorkbookResult(byte[] workbookBytes, String filename) {
    }
}
