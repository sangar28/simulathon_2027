package com.simulathon.repository;

import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface QuizRepository extends JpaRepository<Quiz, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM Quiz q WHERE q.id = :quizId")
    Optional<Quiz> findByIdForUpdate(UUID quizId);

    List<Quiz> findByPhaseIdOrderByCreatedAtDesc(UUID phaseId);

    List<Quiz> findByPhasePhaseCodeOrderByCreatedAtDesc(PhaseCode phaseCode);

    Optional<Quiz> findFirstByPhasePhaseCodeAndStatusOrderByCreatedAtDesc(PhaseCode phaseCode, QuizStatus status);
}
