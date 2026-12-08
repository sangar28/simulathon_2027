package com.simulathon.repository;

import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptStatus;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, UUID> {

    Optional<QuizAttempt> findByIdAndParticipantId(UUID id, UUID participantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM QuizAttempt a WHERE a.id = :id")
    Optional<QuizAttempt> findByIdForUpdate(UUID id);

    Optional<QuizAttempt> findByQuizIdAndParticipantIdAndStatus(
        UUID quizId,
        UUID participantId,
        QuizAttemptStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM QuizAttempt a WHERE a.quiz.id = :quizId AND a.participant.id = :participantId ORDER BY a.attemptNumber DESC")
    List<QuizAttempt> findAllByQuizIdAndParticipantIdForUpdate(UUID quizId, UUID participantId);

    List<QuizAttempt> findByQuizIdAndParticipantIdOrderByAttemptNumberAsc(UUID quizId, UUID participantId);

    List<QuizAttempt> findByQuizIdAndTeamIdOrderByStartedAtAsc(UUID quizId, UUID teamId);

    List<QuizAttempt> findByQuizIdOrderByStartedAtAsc(UUID quizId);

    @Query("SELECT DISTINCT a.team FROM QuizAttempt a WHERE a.quiz.id = :quizId")
    List<com.simulathon.entity.Team> findDistinctTeamsByQuizId(UUID quizId);

    long countByQuizId(UUID quizId);

    boolean existsByQuizId(UUID quizId);

    @Query("SELECT COALESCE(MAX(a.attemptNumber), 0) FROM QuizAttempt a WHERE a.quiz.id = :quizId")
    int findMaxAttemptNumberByQuizId(UUID quizId);

    long countByQuizIdAndParticipantId(UUID quizId, UUID participantId);

    List<QuizAttempt> findByStatusAndDeadlineAtBefore(QuizAttemptStatus status, OffsetDateTime cutoff);
}
