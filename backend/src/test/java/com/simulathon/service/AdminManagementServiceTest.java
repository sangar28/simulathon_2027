package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.simulathon.dto.AdminResponseDto;
import com.simulathon.dto.CreateAdminRequest;
import com.simulathon.dto.ResetAdminPasswordRequest;
import com.simulathon.dto.UpdateAdminRequest;
import com.simulathon.dto.UpdateAdminStatusRequest;
import com.simulathon.entity.Admin;
import com.simulathon.exception.DuplicateResourceException;
import com.simulathon.exception.InvalidAdminOperationException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.AdminRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminManagementServiceTest {

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);

    @Test
    void createsMultipleAdminsWithEqualAdminRoleAndBcrypt12() {
        AdminRepository repo = mock(AdminRepository.class);
        when(repo.existsByUsernameIgnoreCase("ops_admin")).thenReturn(false);
        when(repo.saveAndFlush(any(Admin.class))).thenAnswer(inv -> {
            Admin admin = inv.getArgument(0);
            admin.setId(UUID.randomUUID());
            admin.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
            admin.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC));
            return admin;
        });

        AdminManagementService service = new AdminManagementService(repo, passwordEncoder);

        AdminResponseDto response = service.createAdmin(new CreateAdminRequest("  Ops_Admin ", "StrongOpsPass#2027"));

        assertThat(response.username()).isEqualTo("ops_admin");
        assertThat(response.role()).isEqualTo("ADMIN");
        assertThat(response.active()).isTrue();

        ArgumentCaptor<Admin> captor = ArgumentCaptor.forClass(Admin.class);
        verify(repo).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).startsWith("$2a$12$");
        assertThat(passwordEncoder.matches("StrongOpsPass#2027", captor.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void rejectsDuplicateUsernameOnCreateAndUpdate() {
        AdminRepository repo = mock(AdminRepository.class);
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        Admin first = adminEntity(firstId, "admin_one", true);
        Admin second = adminEntity(secondId, "admin_two", true);

        when(repo.existsByUsernameIgnoreCase("admin_one")).thenReturn(true);
        when(repo.findById(secondId)).thenReturn(Optional.of(second));
        when(repo.findByUsernameIgnoreCase("admin_one")).thenReturn(Optional.of(first));

        AdminManagementService service = new AdminManagementService(repo, passwordEncoder);

        assertThatThrownBy(() -> service.createAdmin(new CreateAdminRequest("ADMIN_ONE", "Password#2027")))
                .isInstanceOf(DuplicateResourceException.class);

        assertThatThrownBy(() -> service.updateAdmin(secondId, new UpdateAdminRequest("ADMIN_ONE")))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void preventsDeactivatingOrDeletingFinalActiveAdminButAllowsWhenAnotherActiveExists() {
        AdminRepository repo = mock(AdminRepository.class);
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        Admin first = adminEntity(firstId, "admin_one", true);
        Admin second = adminEntity(secondId, "admin_two", true);

        when(repo.findById(firstId)).thenReturn(Optional.of(first));
        when(repo.findById(secondId)).thenReturn(Optional.of(second));
        when(repo.saveAndFlush(any(Admin.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminManagementService service = new AdminManagementService(repo, passwordEncoder);

        // Only 1 active admin -> deactivation and deletion must both be blocked
        when(repo.findAllActiveForUpdate()).thenReturn(List.of(first));
        assertThatThrownBy(() -> service.updateAdminStatus(firstId, new UpdateAdminStatusRequest(false)))
                .isInstanceOf(InvalidAdminOperationException.class);
        assertThatThrownBy(() -> service.deleteAdmin(firstId))
                .isInstanceOf(InvalidAdminOperationException.class);
        verify(repo, never()).delete(any());

        // 2 active admins -> deactivating second succeeds cleanly
        when(repo.findAllActiveForUpdate()).thenReturn(List.of(first, second));
        AdminResponseDto deactivated = service.updateAdminStatus(secondId, new UpdateAdminStatusRequest(false));
        assertThat(deactivated.active()).isFalse();

        // Reactivating second also succeeds
        AdminResponseDto reactivated = service.updateAdminStatus(secondId, new UpdateAdminStatusRequest(true));
        assertThat(reactivated.active()).isTrue();
    }

    @Test
    void resetsPasswordAndThrowsNotFoundForMissingAdmin() {
        AdminRepository repo = mock(AdminRepository.class);
        UUID id = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();

        Admin admin = adminEntity(id, "ops_admin", true);
        admin.setPasswordHash(passwordEncoder.encode("OldPassword#1"));

        when(repo.findById(id)).thenReturn(Optional.of(admin));
        when(repo.findById(missingId)).thenReturn(Optional.empty());
        when(repo.saveAndFlush(any(Admin.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminManagementService service = new AdminManagementService(repo, passwordEncoder);
        AdminResponseDto updated = service.resetAdminPassword(id, new ResetAdminPasswordRequest("NewResetPass#2027"));

        assertThat(updated.id()).isEqualTo(id);
        assertThat(passwordEncoder.matches("NewResetPass#2027", admin.getPasswordHash())).isTrue();

        assertThatThrownBy(() -> service.getAdminById(missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Admin adminEntity(UUID id, String username, boolean active) {
        Admin admin = new Admin();
        admin.setId(id);
        admin.setUsername(username);
        admin.setPasswordHash(passwordEncoder.encode("InitialPass#2027"));
        admin.setActive(active);
        admin.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        admin.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return admin;
    }
}
