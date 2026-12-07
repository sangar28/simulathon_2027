package com.simulathon.repository;

import com.simulathon.entity.Admin;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AdminRepository extends JpaRepository<Admin, UUID> {

    Optional<Admin> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    List<Admin> findAllByOrderByCreatedAtAscUsernameAsc();

    long countByActiveTrue();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Admin a WHERE a.active = true")
    List<Admin> findAllActiveForUpdate();
}
