package com.simulathon.controller;

import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.security.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Protected participant endpoints requiring a valid participant JWT.
 */
@RestController
@RequestMapping("/api/v1/participant")
public class ParticipantProfileController {

    @GetMapping("/me")
    public ResponseEntity<AuthenticatedUser> me(@AuthenticationPrincipal AuthenticatedUser user) {
        if (user == null) {
            throw new InvalidCredentialsException("Authentication required");
        }
        return ResponseEntity.ok(user);
    }
}
