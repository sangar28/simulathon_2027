package com.simulathon.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Generates concurrency-safe Team Registration IDs backed by PostgreSQL sequence
 * {@code team_registration_seq} in format {@code TH27-SIM-0001}.
 */
@Component
public class TeamRegistrationIdGenerator {

    private static final String PREFIX = "TH27-SIM-";

    @PersistenceContext
    private EntityManager entityManager;

    public String nextTeamRegistrationId() {
        Number nextVal = (Number) entityManager
            .createNativeQuery("SELECT nextval('team_registration_seq')")
            .getSingleResult();
        return formatRegistrationId(nextVal.longValue());
    }

    public String formatRegistrationId(long sequenceNumber) {
        return String.format("%s%04d", PREFIX, sequenceNumber);
    }
}
