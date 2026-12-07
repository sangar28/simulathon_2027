package com.simulathon.controller;

import com.simulathon.dto.TeamRegistrationRequest;
import com.simulathon.dto.TeamRegistrationResponse;
import com.simulathon.service.TeamRegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public")
public class PublicRegistrationController {

    private final TeamRegistrationService teamRegistrationService;

    public PublicRegistrationController(TeamRegistrationService teamRegistrationService) {
        this.teamRegistrationService = teamRegistrationService;
    }

    @PostMapping("/registration")
    public ResponseEntity<TeamRegistrationResponse> registerTeam(
        @Valid @RequestBody TeamRegistrationRequest request
    ) {
        TeamRegistrationResponse response = teamRegistrationService.registerTeam(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
