package com.simulathon.controller;

import com.simulathon.dto.ParticipantPhaseAccessDto;
import com.simulathon.dto.ParticipantPhaseOverviewDto;
import com.simulathon.entity.PhaseCode;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.ParticipantPhaseService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated participant endpoints for competition round visibility,
 * team shortlist status, and backend-enforced Round 2 / Round 3 eligibility access.
 */
@RestController
@RequestMapping("/api/v1/participant/phases")
public class ParticipantPhaseController {

    private final ParticipantPhaseService participantPhaseService;

    public ParticipantPhaseController(ParticipantPhaseService participantPhaseService) {
        this.participantPhaseService = participantPhaseService;
    }

    @GetMapping
    public ResponseEntity<List<ParticipantPhaseOverviewDto>> listPhases(
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(participantPhaseService.listParticipantPhases(participantUser));
    }

    @GetMapping("/shortlist-status")
    public ResponseEntity<com.simulathon.dto.ParticipantShortlistStatusDto> getShortlistStatus(
        @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(participantPhaseService.getShortlistStatus(user));
    }

    @GetMapping("/{phaseCode}/access")
    public ResponseEntity<ParticipantPhaseAccessDto> getAuthorizedPhaseAccess(
        @PathVariable PhaseCode phaseCode,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(participantPhaseService.getAuthorizedPhaseAccess(phaseCode, participantUser));
    }
}
