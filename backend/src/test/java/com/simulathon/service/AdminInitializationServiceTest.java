package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.simulathon.config.AdminInitializationProperties;
import com.simulathon.config.AdminInitializationRunner;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.repository.AdminRepository;
import com.simulathon.service.AdminInitializationService.InitializationStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

@ExtendWith(OutputCaptureExtension.class)
class AdminInitializationServiceTest {

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);

    @Test
    void createsFirstAdminWhenTableEmptyAndCredentialsConfigured() {
        AdminRepository adminRepository = mock(AdminRepository.class);
        RecordingTransactionManager txManager = new RecordingTransactionManager();
        when(adminRepository.count()).thenReturn(0L);
        when(adminRepository.existsByUsernameIgnoreCase("simulathon_admin")).thenReturn(false);
        when(adminRepository.saveAndFlush(any(Admin.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminInitializationProperties props = properties(true, "  Simulathon_Admin ", "StrongAdminPass#2027");
        AdminInitializationService service =
                new AdminInitializationService(adminRepository, passwordEncoder, props, txManager);

        InitializationStatus status = service.initializeFirstAdmin();

        assertThat(status).isEqualTo(InitializationStatus.CREATED);
        assertThat(txManager.commitCount).isEqualTo(1);
        assertThat(txManager.rollbackCount).isZero();

        ArgumentCaptor<Admin> captor = ArgumentCaptor.forClass(Admin.class);
        verify(adminRepository).saveAndFlush(captor.capture());
        Admin saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("simulathon_admin");
        assertThat(saved.getRole()).isEqualTo(AdminRole.SUPER_ADMIN);
        assertThat(saved.getPasswordHash()).startsWith("$2a$12$");
        assertThat(passwordEncoder.matches("StrongAdminPass#2027", saved.getPasswordHash())).isTrue();
    }

    @Test
    void doesNotCreateOrOverwriteWhenAdminAlreadyExists() {
        AdminRepository adminRepository = mock(AdminRepository.class);
        RecordingTransactionManager txManager = new RecordingTransactionManager();
        when(adminRepository.count()).thenReturn(1L);

        AdminInitializationProperties props = properties(true, "new_admin", "NewPassword#2027");
        AdminInitializationService service =
                new AdminInitializationService(adminRepository, passwordEncoder, props, txManager);

        InitializationStatus status = service.initializeFirstAdmin();

        assertThat(status).isEqualTo(InitializationStatus.ALREADY_EXISTS);
        verify(adminRepository, never()).save(any());
        verify(adminRepository, never()).saveAndFlush(any());
        verify(adminRepository, never()).existsByUsernameIgnoreCase(any());
    }

    @Test
    void logsClearWarningWithoutSecretsWhenTableEmptyAndCredentialsMissing(CapturedOutput output) {
        AdminRepository adminRepository = mock(AdminRepository.class);
        RecordingTransactionManager txManager = new RecordingTransactionManager();
        when(adminRepository.count()).thenReturn(0L);

        AdminInitializationProperties emptyProps = properties(true, "", "");
        AdminInitializationService emptyService =
                new AdminInitializationService(adminRepository, passwordEncoder, emptyProps, txManager);

        assertThat(emptyService.initializeFirstAdmin()).isEqualTo(InitializationStatus.SKIPPED_MISSING_CREDENTIALS);
        assertThat(output.getOut())
                .contains("No admin accounts exist in database")
                .contains("ADMIN_INITIAL_USERNAME")
                .contains("ADMIN_INITIAL_PASSWORD");

        AdminInitializationProperties partialProps = properties(true, "only_username", " ");
        AdminInitializationService partialService =
                new AdminInitializationService(adminRepository, passwordEncoder, partialProps, txManager);

        assertThat(partialService.initializeFirstAdmin()).isEqualTo(InitializationStatus.SKIPPED_MISSING_CREDENTIALS);
        assertThat(output.getOut()).doesNotContain("only_username");
        verify(adminRepository, never()).saveAndFlush(any());
    }

    @Test
    void preventsDuplicateInitializationSequentiallyAndOnConcurrentConstraintViolation() {
        AdminRepository sequentialRepo = mock(AdminRepository.class);
        RecordingTransactionManager txManager = new RecordingTransactionManager();
        when(sequentialRepo.count()).thenReturn(0L, 1L);
        when(sequentialRepo.existsByUsernameIgnoreCase("root_admin")).thenReturn(false);
        when(sequentialRepo.saveAndFlush(any(Admin.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminInitializationProperties props = properties(true, "root_admin", "RootAdminPass#2027");
        AdminInitializationService sequentialService =
                new AdminInitializationService(sequentialRepo, passwordEncoder, props, txManager);

        assertThat(sequentialService.initializeFirstAdmin()).isEqualTo(InitializationStatus.CREATED);
        assertThat(sequentialService.initializeFirstAdmin()).isEqualTo(InitializationStatus.ALREADY_EXISTS);
        verify(sequentialRepo, times(1)).saveAndFlush(any(Admin.class));

        AdminRepository concurrentRepo = mock(AdminRepository.class);
        RecordingTransactionManager concurrentTxManager = new RecordingTransactionManager();
        when(concurrentRepo.count()).thenReturn(0L, 1L);
        when(concurrentRepo.existsByUsernameIgnoreCase("root_admin")).thenReturn(false);
        when(concurrentRepo.saveAndFlush(any(Admin.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates uk_admins_username_lower"));

        AdminInitializationService concurrentService =
                new AdminInitializationService(concurrentRepo, passwordEncoder, props, concurrentTxManager);

        assertThat(concurrentService.initializeFirstAdmin()).isEqualTo(InitializationStatus.ALREADY_EXISTS);
        assertThat(concurrentTxManager.rollbackCount).isEqualTo(1);
    }

    @Test
    void rollsBackTransactionAndRedactsSecretsOnValidationOrPersistenceFailure(CapturedOutput output) {
        AdminRepository adminRepository = mock(AdminRepository.class);
        RecordingTransactionManager txManager = new RecordingTransactionManager();
        when(adminRepository.count()).thenReturn(0L);
        when(adminRepository.existsByUsernameIgnoreCase("root_admin")).thenReturn(false);
        when(adminRepository.saveAndFlush(any(Admin.class))).thenThrow(new IllegalStateException("DB write failed"));

        AdminInitializationService persistenceFailService = new AdminInitializationService(
                adminRepository,
                passwordEncoder,
                properties(true, "root_admin", "RootAdminPass#2027"),
                txManager
        );

        assertThatThrownBy(persistenceFailService::initializeFirstAdmin)
                .isInstanceOf(IllegalStateException.class);
        assertThat(txManager.rollbackCount).isEqualTo(1);
        assertThat(txManager.commitCount).isZero();

        AdminInitializationProperties shortPasswordProps = properties(true, "root_admin", "short");
        assertThat(shortPasswordProps.toString()).doesNotContain("short").contains("[PROTECTED]");

        AdminInitializationService invalidPropsService = new AdminInitializationService(
                adminRepository, passwordEncoder, shortPasswordProps, new RecordingTransactionManager()
        );

        assertThatThrownBy(invalidPropsService::initializeFirstAdmin)
                .isInstanceOf(IllegalArgumentException.class);

        AdminInitializationRunner runner = new AdminInitializationRunner(invalidPropsService);
        runner.run(new DefaultApplicationArguments());
        assertThat(output.getOut()).doesNotContain("short");

        AdminInitializationService over72BytesService = new AdminInitializationService(
                adminRepository,
                passwordEncoder,
                properties(true, "root_admin", "p".repeat(73)),
                new RecordingTransactionManager()
        );
        assertThatThrownBy(over72BytesService::initializeFirstAdmin)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("72 UTF-8 bytes");
    }

    private AdminInitializationProperties properties(boolean enabled, String username, String password) {
        AdminInitializationProperties props = new AdminInitializationProperties();
        props.setEnabled(enabled);
        props.setInitialUsername(username);
        props.setInitialPassword(password);
        return props;
    }

    private static class RecordingTransactionManager extends AbstractPlatformTransactionManager {

        int commitCount;
        int rollbackCount;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            commitCount++;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbackCount++;
        }
    }
}
