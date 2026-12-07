package com.simulathon.config;

import com.simulathon.service.AdminInitializationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

/**
 * Startup runner that invokes one-time initial admin creation if needed.
 * Never exposes credentials in logs and allows the application to start cleanly if the DB is
 * temporarily unavailable or credentials are omitted.
 */
@Component
public class AdminInitializationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializationRunner.class);

    private final AdminInitializationService adminInitializationService;

    public AdminInitializationRunner(AdminInitializationService adminInitializationService) {
        this.adminInitializationService = adminInitializationService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            adminInitializationService.initializeFirstAdmin();
        } catch (DataAccessException | TransactionException ex) {
            log.warn("Skipping startup first-admin initialization because the database is unavailable ({})", ex.getClass().getSimpleName());
        } catch (IllegalArgumentException ex) {
            log.error("Invalid initial admin configuration; skipping admin creation: {}", ex.getMessage());
        }
    }
}
