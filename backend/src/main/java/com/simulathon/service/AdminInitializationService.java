package com.simulathon.service;

import com.simulathon.config.AdminInitializationProperties;
import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.repository.AdminRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Bootstraps the very first admin account once when the {@code admins} table is empty.
 * Never overwrites existing admins and never creates additional admins once one exists.
 */
@Service
public class AdminInitializationService {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializationService.class);
    private static final int MIN_USERNAME_LENGTH = 3;
    private static final int MAX_USERNAME_LENGTH = 100;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int BCRYPT_MAX_BYTES = 72;

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminInitializationProperties properties;
    private final TransactionTemplate transactionTemplate;

    public AdminInitializationService(
            AdminRepository adminRepository,
            PasswordEncoder passwordEncoder,
            AdminInitializationProperties properties,
            PlatformTransactionManager transactionManager
    ) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public InitializationStatus initializeFirstAdmin() {
        if (!properties.isEnabled()) {
            log.debug("Initial admin bootstrap is disabled via configuration");
            return InitializationStatus.SKIPPED_DISABLED;
        }

        try {
            InitializationStatus status = transactionTemplate.execute(txStatus -> executeInitialization());
            return status != null ? status : InitializationStatus.ALREADY_EXISTS;
        } catch (DataIntegrityViolationException ex) {
            // Concurrent instance inserted the initial admin first; preserve existing record.
            if (adminRepository.count() > 0) {
                log.info("Initial admin already created by a concurrent startup; preserving existing admin account");
                return InitializationStatus.ALREADY_EXISTS;
            }
            throw ex;
        }
    }

    private InitializationStatus executeInitialization() {
        if (adminRepository.count() > 0) {
            log.debug("Admin account already exists; skipping first-admin initialization");
            return InitializationStatus.ALREADY_EXISTS;
        }

        String rawUsername = properties.getInitialUsername();
        String rawPassword = properties.getInitialPassword();
        if (isBlank(rawUsername) || isBlank(rawPassword)) {
            log.warn(
                "No admin accounts exist in database, and ADMIN_INITIAL_USERNAME / ADMIN_INITIAL_PASSWORD are not both set; skipping first-admin initialization"
            );
            return InitializationStatus.SKIPPED_MISSING_CREDENTIALS;
        }

        String normalizedUsername = normalizeAndValidateUsername(rawUsername);
        validatePassword(rawPassword);

        if (adminRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            log.info("Initial admin username already exists; preserving existing admin account");
            return InitializationStatus.ALREADY_EXISTS;
        }

        Admin admin = new Admin();
        admin.setUsername(normalizedUsername);
        admin.setPasswordHash(passwordEncoder.encode(rawPassword));
        admin.setRole(AdminRole.SUPER_ADMIN);
        admin.setActive(true);
        adminRepository.saveAndFlush(admin);

        log.info("First SUPER_ADMIN account initialized successfully");
        return InitializationStatus.CREATED;
    }

    private String normalizeAndValidateUsername(String rawUsername) {
        String normalized = rawUsername.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() < MIN_USERNAME_LENGTH || normalized.length() > MAX_USERNAME_LENGTH) {
            throw new IllegalArgumentException(
                "ADMIN_INITIAL_USERNAME must be between " + MIN_USERNAME_LENGTH + " and " + MAX_USERNAME_LENGTH + " characters"
            );
        }
        for (int i = 0; i < normalized.length(); i++) {
            if (Character.isWhitespace(normalized.charAt(i))) {
                throw new IllegalArgumentException("ADMIN_INITIAL_USERNAME must not contain whitespace");
            }
        }
        return normalized;
    }

    private void validatePassword(String rawPassword) {
        if (rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                "ADMIN_INITIAL_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters"
            );
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new IllegalArgumentException(
                "ADMIN_INITIAL_PASSWORD must not exceed " + BCRYPT_MAX_BYTES + " UTF-8 bytes"
            );
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public enum InitializationStatus {
        CREATED,
        ALREADY_EXISTS,
        SKIPPED_MISSING_CREDENTIALS,
        SKIPPED_DISABLED
    }
}
