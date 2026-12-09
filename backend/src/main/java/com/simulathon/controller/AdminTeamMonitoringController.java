package com.simulathon.controller;

import com.simulathon.dto.AdminTeamDetailResponse;
import com.simulathon.dto.AdminTeamListResponse;
import com.simulathon.service.AdminTeamMonitoringService;
import com.simulathon.service.AdminTeamMonitoringService.ExportWorkbookResult;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated administrator endpoints for monitoring registered teams,
 * inspecting complete member rosters, and exporting `.xlsx` workbooks.
 * Accessible to both ADMIN and SUPER_ADMIN roles.
 */
@RestController
@RequestMapping("/api/v1/admin/teams")
public class AdminTeamMonitoringController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final AdminTeamMonitoringService teamMonitoringService;

    public AdminTeamMonitoringController(AdminTeamMonitoringService teamMonitoringService) {
        this.teamMonitoringService = teamMonitoringService;
    }

    @GetMapping
    public ResponseEntity<AdminTeamListResponse> listTeams(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String college,
        @RequestParam(defaultValue = "TEAM_REGISTRATION_ID") String sortBy,
        @RequestParam(defaultValue = "ASC") String sortDir,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(
            teamMonitoringService.listTeams(search, college, sortBy, sortDir, page, size)
        );
    }

    @GetMapping("/{teamId}")
    public ResponseEntity<AdminTeamDetailResponse> getTeamDetail(@PathVariable UUID teamId) {
        return ResponseEntity.ok(teamMonitoringService.getTeamDetail(teamId));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportTeams(
        @RequestParam(required = false) String search,
        @RequestParam(required = false) String college,
        @RequestParam(defaultValue = "TEAM_REGISTRATION_ID") String sortBy,
        @RequestParam(defaultValue = "ASC") String sortDir
    ) {
        ExportWorkbookResult export = teamMonitoringService.exportTeamsWorkbook(
            search,
            college,
            sortBy,
            sortDir
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX_MEDIA_TYPE);
        headers.setContentDisposition(
            ContentDisposition.attachment().filename(export.filename()).build()
        );
        headers.setContentLength(export.workbookBytes().length);

        return ResponseEntity.ok().headers(headers).body(export.workbookBytes());
    }
}
