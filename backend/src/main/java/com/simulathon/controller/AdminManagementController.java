package com.simulathon.controller;

import com.simulathon.dto.AdminResponseDto;
import com.simulathon.dto.CreateAdminRequest;
import com.simulathon.dto.ResetAdminPasswordRequest;
import com.simulathon.dto.UpdateAdminRequest;
import com.simulathon.dto.UpdateAdminStatusRequest;
import com.simulathon.security.AuthenticatedUser;
import com.simulathon.service.AdminManagementService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated SUPER_ADMIN endpoints for administrator account lifecycle management.
 */
@RestController
@RequestMapping("/api/v1/admin/admins")
public class AdminManagementController {

    private final AdminManagementService adminManagementService;

    public AdminManagementController(AdminManagementService adminManagementService) {
        this.adminManagementService = adminManagementService;
    }

    @PostMapping
    public ResponseEntity<AdminResponseDto> createAdmin(
            @Valid @RequestBody CreateAdminRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentAdmin
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminManagementService.createAdmin(request, currentAdmin));
    }

    @GetMapping
    public ResponseEntity<List<AdminResponseDto>> listAdmins() {
        return ResponseEntity.ok(adminManagementService.listAdmins());
    }

    @GetMapping("/{id}")
    public ResponseEntity<AdminResponseDto> getAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(adminManagementService.getAdminById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<AdminResponseDto> updateAdmin(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAdminRequest request
    ) {
        return ResponseEntity.ok(adminManagementService.updateAdmin(id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<AdminResponseDto> updateAdminStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAdminStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser currentAdmin
    ) {
        return ResponseEntity.ok(adminManagementService.updateAdminStatus(id, request, currentAdmin));
    }

    @PatchMapping("/{id}/password")
    public ResponseEntity<AdminResponseDto> resetAdminPassword(
            @PathVariable UUID id,
            @Valid @RequestBody ResetAdminPasswordRequest request
    ) {
        return ResponseEntity.ok(adminManagementService.resetAdminPassword(id, request));
    }
}
