package com.simulathon.service;

import com.simulathon.dto.AdminResponseDto;
import com.simulathon.dto.CreateAdminRequest;
import com.simulathon.dto.ResetAdminPasswordRequest;
import com.simulathon.dto.UpdateAdminRequest;
import com.simulathon.dto.UpdateAdminStatusRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.exception.DuplicateResourceException;
import com.simulathon.exception.InvalidAdminOperationException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.AdminRepository;
import com.simulathon.security.AuthenticatedUser;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages administrator accounts under SUPER_ADMIN / ADMIN role separation.
 */
@Service
public class AdminManagementService {

    private static final Logger log = LoggerFactory.getLogger(AdminManagementService.class);

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminManagementService(AdminRepository adminRepository, PasswordEncoder passwordEncoder) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AdminResponseDto createAdmin(CreateAdminRequest request) {
        return createAdmin(request, null);
    }

    @Transactional
    public AdminResponseDto createAdmin(CreateAdminRequest request, AuthenticatedUser actor) {
        String normalizedUsername = normalizeUsername(request.username());

        if (adminRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new DuplicateResourceException("An admin with this username already exists");
        }

        Admin admin = new Admin();
        admin.setUsername(normalizedUsername);
        admin.setPasswordHash(passwordEncoder.encode(request.password()));
        admin.setRole(AdminRole.ADMIN);
        admin.setActive(true);

        Admin saved = adminRepository.saveAndFlush(admin);
        log.info(
            "AUDIT admin_created actorAdminId={} targetAdminId={} role={}",
            actor != null ? actor.id() : null,
            saved.getId(),
            saved.getRole()
        );
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AdminResponseDto> listAdmins() {
        return adminRepository.findAllByOrderByCreatedAtAscUsernameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminResponseDto getAdminById(UUID id) {
        Admin admin = findAdminOrThrow(id);
        return toResponse(admin);
    }

    @Transactional
    public AdminResponseDto updateAdmin(UUID id, UpdateAdminRequest request) {
        Admin admin = findAdminOrThrow(id);
        String normalizedUsername = normalizeUsername(request.username());

        Optional<Admin> existingWithUsername = adminRepository.findByUsernameIgnoreCase(normalizedUsername);
        if (existingWithUsername.isPresent() && !existingWithUsername.get().getId().equals(id)) {
            throw new DuplicateResourceException("An admin with this username already exists");
        }

        admin.setUsername(normalizedUsername);
        Admin saved = adminRepository.saveAndFlush(admin);
        log.info("Updated admin account with id {}", saved.getId());
        return toResponse(saved);
    }

    @Transactional
    public AdminResponseDto updateAdminStatus(UUID id, UpdateAdminStatusRequest request) {
        return updateAdminStatus(id, request, null);
    }

    @Transactional
    public AdminResponseDto updateAdminStatus(
            UUID id,
            UpdateAdminStatusRequest request,
            AuthenticatedUser actor
    ) {
        Admin admin = findAdminOrThrow(id);
        boolean targetActive = Boolean.TRUE.equals(request.active());

        if (!targetActive && actor != null && actor.id() != null && actor.id().equals(id)) {
            throw new InvalidAdminOperationException("You cannot disable your own administrator account");
        }

        if (!targetActive && admin.isActive()) {
            if (admin.getRole() == AdminRole.SUPER_ADMIN) {
                ensureNotFinalActiveSuperAdmin();
            }
            ensureNotFinalActiveAdmin();
        }

        admin.setActive(targetActive);
        Admin saved = adminRepository.saveAndFlush(admin);
        log.info(
            "AUDIT admin_status_updated actorAdminId={} targetAdminId={} role={} active={}",
            actor != null ? actor.id() : null,
            saved.getId(),
            saved.getRole(),
            saved.isActive()
        );
        return toResponse(saved);
    }

    @Transactional
    public AdminResponseDto resetAdminPassword(UUID id, ResetAdminPasswordRequest request) {
        Admin admin = findAdminOrThrow(id);
        admin.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        Admin saved = adminRepository.saveAndFlush(admin);
        log.info("Reset password for admin account with id {}", saved.getId());
        return toResponse(saved);
    }

    @Transactional
    public void deleteAdmin(UUID id) {
        deleteAdmin(id, null);
    }

    @Transactional
    public void deleteAdmin(UUID id, AuthenticatedUser actor) {
        if (actor != null && actor.id() != null && actor.id().equals(id)) {
            throw new InvalidAdminOperationException("You cannot delete your own administrator account");
        }
        Admin admin = findAdminOrThrow(id);
        if (admin.isActive()) {
            if (admin.getRole() == AdminRole.SUPER_ADMIN) {
                ensureNotFinalActiveSuperAdmin();
            }
            ensureNotFinalActiveAdmin();
        }
        adminRepository.delete(admin);
        log.info("AUDIT admin_deleted actorAdminId={} targetAdminId={}", actor != null ? actor.id() : null, id);
    }

    private void ensureNotFinalActiveSuperAdmin() {
        List<Admin> lockedSuperAdmins = adminRepository.findAllActiveByRoleForUpdate(AdminRole.SUPER_ADMIN);
        long activeSuperCount = !lockedSuperAdmins.isEmpty()
            ? lockedSuperAdmins.size()
            : adminRepository.countByRoleAndActiveTrue(AdminRole.SUPER_ADMIN);
        if (activeSuperCount <= 1) {
            throw new InvalidAdminOperationException("Cannot deactivate or delete the final active super admin account");
        }
    }

    private void ensureNotFinalActiveAdmin() {
        List<Admin> lockedActive = adminRepository.findAllActiveForUpdate();
        long activeCount = !lockedActive.isEmpty() ? lockedActive.size() : adminRepository.countByActiveTrue();
        if (activeCount <= 1) {
            throw new InvalidAdminOperationException("Cannot deactivate or delete the final active admin account");
        }
    }

    private Admin findAdminOrThrow(UUID id) {
        return adminRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Admin account not found"));
    }

    private String normalizeUsername(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private AdminResponseDto toResponse(Admin admin) {
        AdminRole resolvedRole = admin.getRole() != null ? admin.getRole() : AdminRole.ADMIN;
        return new AdminResponseDto(
                admin.getId(),
                admin.getUsername(),
                resolvedRole.name(),
                admin.isActive(),
                admin.getCreatedAt(),
                admin.getUpdatedAt()
        );
    }
}
