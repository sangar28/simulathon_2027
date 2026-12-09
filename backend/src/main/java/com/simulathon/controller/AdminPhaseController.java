package com.simulathon.controller;

import com.simulathon.dto.AdminPhaseUpsertRequest;
import com.simulathon.dto.AdminShortlistDecisionRequest;
import com.simulathon.dto.AdminShortlistDecisionResponse;
import com.simulathon.dto.AdminShortlistHistoryEntryDto;
import com.simulathon.entity.PhaseCode;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.AdminQuizManagementService;
import com.simulathon.service.AdminRound1MonitoringService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated admin endpoints for configuring competition round schedules,
 * manual shortlisting, and decision audit history.
 */
@RestController
@RequestMapping("/api/v1/admin/phases")
public class AdminPhaseController {

    private final AdminQuizManagementService quizManagementService;
    private final AdminRound1MonitoringService monitoringService;

    public AdminPhaseController(
        AdminQuizManagementService quizManagementService,
        AdminRound1MonitoringService monitoringService
    ) {
        this.quizManagementService = quizManagementService;
        this.monitoringService = monitoringService;
    }

    @GetMapping
    public ResponseEntity<List<AdminPhaseUpsertRequest.Response>> listPhases() {
        return ResponseEntity.ok(quizManagementService.listPhases());
    }

    @PutMapping("/{phaseCode}")
    public ResponseEntity<AdminPhaseUpsertRequest.Response> upsertPhase(
        @PathVariable PhaseCode phaseCode,
        @Valid @RequestBody AdminPhaseUpsertRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(quizManagementService.upsertPhase(phaseCode, request, adminUser));
    }

    @PostMapping("/{phaseCode}/teams/{teamId}/shortlist")
    public ResponseEntity<AdminShortlistDecisionResponse> shortlistTeam(
        @PathVariable PhaseCode phaseCode,
        @PathVariable UUID teamId,
        @Valid @RequestBody AdminShortlistDecisionRequest request,
        @AuthenticationPrincipal AuthenticatedUser adminUser
    ) {
        return ResponseEntity.ok(
            monitoringService.applyRound1ShortlistDecision(phaseCode, teamId, request, adminUser)
        );
    }

    @GetMapping("/{phaseCode}/teams/{teamId}/shortlist-history")
    public ResponseEntity<List<AdminShortlistHistoryEntryDto>> getShortlistHistory(
        @PathVariable PhaseCode phaseCode,
        @PathVariable UUID teamId
    ) {
        return ResponseEntity.ok(monitoringService.getShortlistHistory(phaseCode, teamId));
    }

    @GetMapping("/{phaseCode}/shortlist-history")
    public ResponseEntity<List<AdminShortlistHistoryEntryDto>> listPhaseShortlistHistory(
        @PathVariable PhaseCode phaseCode
    ) {
        return ResponseEntity.ok(monitoringService.listPhaseShortlistHistory(phaseCode));
    }
}
