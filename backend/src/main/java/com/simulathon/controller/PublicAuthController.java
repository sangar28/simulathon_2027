package com.simulathon.controller;

import com.simulathon.dto.AdminLoginRequest;
import com.simulathon.dto.AdminLoginResponse;
import com.simulathon.dto.ParticipantLoginRequest;
import com.simulathon.dto.ParticipantLoginResponse;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.security.LoginRateLimiter;
import com.simulathon.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public authentication endpoints for participants (LEADER / MEMBER) and admins.
 */
@RestController
@RequestMapping("/api/v1/public/auth")
public class PublicAuthController {

    private final AuthService authService;
    private final LoginRateLimiter loginRateLimiter;

    public PublicAuthController(AuthService authService, LoginRateLimiter loginRateLimiter) {
        this.authService = authService;
        this.loginRateLimiter = loginRateLimiter;
    }

    @PostMapping("/participant/login")
    public ResponseEntity<ParticipantLoginResponse> loginParticipant(
            @Valid @RequestBody ParticipantLoginRequest request,
            HttpServletRequest httpRequest
    ) {
        String clientIp = loginRateLimiter.resolveClientIp(httpRequest);
        loginRateLimiter.checkParticipantAllowed(clientIp, request.teamRegistrationId(), request.email());

        try {
            ParticipantLoginResponse response = authService.loginParticipant(request);
            loginRateLimiter.recordParticipantSuccess(clientIp, request.teamRegistrationId(), request.email());
            return ResponseEntity.ok(response);
        } catch (InvalidCredentialsException ex) {
            loginRateLimiter.recordParticipantFailure(clientIp, request.teamRegistrationId(), request.email());
            throw ex;
        }
    }

    @PostMapping("/admin/login")
    public ResponseEntity<AdminLoginResponse> loginAdmin(
            @Valid @RequestBody AdminLoginRequest request,
            HttpServletRequest httpRequest
    ) {
        String clientIp = loginRateLimiter.resolveClientIp(httpRequest);
        loginRateLimiter.checkAdminAllowed(clientIp, request.username());

        try {
            AdminLoginResponse response = authService.loginAdmin(request);
            loginRateLimiter.recordAdminSuccess(clientIp, request.username());
            return ResponseEntity.ok(response);
        } catch (InvalidCredentialsException ex) {
            loginRateLimiter.recordAdminFailure(clientIp, request.username());
            throw ex;
        }
    }
}
