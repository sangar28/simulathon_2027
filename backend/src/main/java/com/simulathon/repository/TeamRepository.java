package com.simulathon.repository;

import com.simulathon.entity.Team;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<Team, UUID> {

    Optional<Team> findByTeamRegistrationId(String teamRegistrationId);

    boolean existsByTeamRegistrationId(String teamRegistrationId);

    boolean existsByTeamNameIgnoreCase(String teamName);

    List<Team> findAllByOrderByTeamRegistrationIdAsc();
}
