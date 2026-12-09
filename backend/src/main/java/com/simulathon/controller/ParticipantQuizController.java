package com.simulathon.controller;

import com.simulathon.dto.ParticipantAnswerSaveResponse;
import com.simulathon.dto.ParticipantQuizAttemptViewDto;
import com.simulathon.dto.ParticipantQuizResultDto;
import com.simulathon.dto.ParticipantQuizSubmissionResponse;
import com.simulathon.dto.ParticipantQuizSummaryDto;
import com.simulathon.dto.ParticipantSecurityEventResponse;
import com.simulathon.dto.RecordSecurityEventRequest;
import com.simulathon.dto.SaveQuizAnswerRequest;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.security.LoginRateLimiter;
import com.simulathon.service.ParticipantQuizService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
 * Authenticated participant endpoints for Round 1 Engineering Olympiad quiz availability,
 * attempt creation, randomized question delivery, answer persistence, submission, and results.
 */
@RestController
@RequestMapping("/api/v1/participant/quizzes")
public class ParticipantQuizController {

    private final ParticipantQuizService participantQuizService;
    private final LoginRateLimiter loginRateLimiter;

    public ParticipantQuizController(
        ParticipantQuizService participantQuizService,
        LoginRateLimiter loginRateLimiter
    ) {
        this.participantQuizService = participantQuizService;
        this.loginRateLimiter = loginRateLimiter;
    }

    @GetMapping
    public ResponseEntity<List<ParticipantQuizSummaryDto>> listAvailableQuizzes(
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(participantQuizService.listAvailableQuizzes(participantUser));
    }

    @GetMapping("/{quizId}")
    public ResponseEntity<ParticipantQuizSummaryDto> getQuizInfo(
        @PathVariable UUID quizId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(participantQuizService.getQuizInfo(quizId, participantUser));
    }

    @PostMapping("/{quizId}/attempts")
    public ResponseEntity<ParticipantQuizAttemptViewDto> startAttempt(
        @PathVariable UUID quizId,
        @AuthenticationPrincipal AuthenticatedUser participantUser,
        HttpServletRequest request
    ) {
        ParticipantQuizAttemptViewDto created = participantQuizService.startAttempt(
            quizId,
            participantUser,
            loginRateLimiter.resolveClientIp(request),
            request.getHeader(HttpHeaders.USER_AGENT)
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{quizId}/attempts/active")
    public ResponseEntity<ParticipantQuizAttemptViewDto> getActiveAttempt(
        @PathVariable UUID quizId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(participantQuizService.getActiveAttempt(quizId, participantUser));
    }

    @GetMapping("/{quizId}/attempts/{attemptId}")
    public ResponseEntity<ParticipantQuizAttemptViewDto> getAttempt(
        @PathVariable UUID quizId,
        @PathVariable UUID attemptId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(participantQuizService.getAttempt(quizId, attemptId, participantUser));
    }

    @PutMapping("/{quizId}/attempts/{attemptId}/answers")
    public ResponseEntity<ParticipantAnswerSaveResponse> saveAnswer(
        @PathVariable UUID quizId,
        @PathVariable UUID attemptId,
        @Valid @RequestBody SaveQuizAnswerRequest requestBody,
        @AuthenticationPrincipal AuthenticatedUser participantUser,
        HttpServletRequest request
    ) {
        ParticipantAnswerSaveResponse response = participantQuizService.saveAnswer(
            quizId,
            attemptId,
            requestBody,
            participantUser,
            loginRateLimiter.resolveClientIp(request),
            request.getHeader(HttpHeaders.USER_AGENT)
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{quizId}/attempts/{attemptId}/submit")
    public ResponseEntity<ParticipantQuizSubmissionResponse> submitAttempt(
        @PathVariable UUID quizId,
        @PathVariable UUID attemptId,
        @AuthenticationPrincipal AuthenticatedUser participantUser,
        HttpServletRequest request
    ) {
        ParticipantQuizSubmissionResponse response = participantQuizService.submitAttempt(
            quizId,
            attemptId,
            participantUser,
            loginRateLimiter.resolveClientIp(request),
            request.getHeader(HttpHeaders.USER_AGENT)
        );
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{quizId}/result")
    public ResponseEntity<ParticipantQuizResultDto> getResult(
        @PathVariable UUID quizId,
        @AuthenticationPrincipal AuthenticatedUser participantUser
    ) {
        return ResponseEntity.ok(participantQuizService.getParticipantResult(quizId, participantUser));
    }

    @PostMapping("/{quizId}/attempts/{attemptId}/security-events")
    public ResponseEntity<ParticipantSecurityEventResponse> recordSecurityEvent(
        @PathVariable UUID quizId,
        @PathVariable UUID attemptId,
        @Valid @RequestBody RecordSecurityEventRequest requestBody,
        @AuthenticationPrincipal AuthenticatedUser participantUser,
        HttpServletRequest request
    ) {
        ParticipantSecurityEventResponse response = participantQuizService.recordSecurityEvent(
            quizId,
            attemptId,
            requestBody,
            participantUser,
            loginRateLimiter.resolveClientIp(request),
            request.getHeader(HttpHeaders.USER_AGENT)
        );
        return ResponseEntity.ok(response);
    }
}
