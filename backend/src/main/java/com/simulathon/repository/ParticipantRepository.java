package com.simulathon.repository;

import com.simulathon.entity.Participant;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ParticipantRepository extends JpaRepository<Participant, UUID> {

    Optional<Participant> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<Participant> findByTeamId(UUID teamId);

    List<Participant> findByTeamIdOrderByRoleAscFullNameAsc(UUID teamId);

    @EntityGraph(attributePaths = "team")
    List<Participant> findByTeamIdInOrderByRoleAscFullNameAsc(Collection<UUID> teamIds);

    @EntityGraph(attributePaths = "team")
    List<Participant> findAllByOrderByRoleAscFullNameAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Participant p WHERE p.id = :id")
    Optional<Participant> findByIdForUpdate(UUID id);
}
