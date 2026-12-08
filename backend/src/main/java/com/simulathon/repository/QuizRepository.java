package com.simulathon.repository;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizRepository extends JpaRepository<Quiz, UUID> {

    List<Quiz> findByPhaseIdOrderByCreatedAtDesc(UUID phaseId);

    List<Quiz> findByPhasePhaseCodeOrderByCreatedAtDesc(PhaseCode phaseCode);

    Optional<Quiz> findFirstByPhasePhaseCodeAndStatusOrderByCreatedAtDesc(PhaseCode phaseCode, QuizStatus status);
}
