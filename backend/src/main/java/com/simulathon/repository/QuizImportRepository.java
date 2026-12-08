package com.simulathon.repository;

import com.simulathon.entity.QuizImport;
import com.simulathon.entity.QuizImportStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface QuizImportRepository extends JpaRepository<QuizImport, UUID> {

    List<QuizImport> findByQuizIdOrderByCreatedAtDesc(UUID quizId);

    Optional<QuizImport> findByIdAndQuizId(UUID id, UUID quizId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM QuizImport i WHERE i.id = :id AND i.quiz.id = :quizId")
    Optional<QuizImport> findByIdAndQuizIdForUpdate(UUID id, UUID quizId);

    boolean existsByQuizIdAndFileSha256AndStatus(UUID quizId, String fileSha256, QuizImportStatus status);

    List<QuizImport> findByQuizIdAndStatusOrderByCreatedAtDesc(UUID quizId, QuizImportStatus status);
}
