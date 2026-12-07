package com.simulathon.repository;

import com.simulathon.entity.Participant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParticipantRepository extends JpaRepository<Participant, UUID> {

    Optional<Participant> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<Participant> findByTeamId(UUID teamId);
}
