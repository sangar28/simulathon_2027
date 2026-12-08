package com.simulathon.repository;

import com.simulathon.entity.QuizQuestion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, UUID> {

    @EntityGraph(attributePaths = "options")
    List<QuizQuestion> findByQuizIdAndActiveTrueOrderByQuestionOrderAsc(UUID quizId);

    @EntityGraph(attributePaths = "options")
    List<QuizQuestion> findByQuizIdOrderByQuestionOrderAsc(UUID quizId);

    Optional<QuizQuestion> findByIdAndQuizId(UUID id, UUID quizId);

    @EntityGraph(attributePaths = "options")
    Optional<QuizQuestion> findWithOptionsByIdAndQuizId(UUID id, UUID quizId);

    boolean existsByQuizIdAndQuestionHash(UUID quizId, String questionHash);

    Optional<QuizQuestion> findByQuizIdAndQuestionOrder(UUID quizId, int questionOrder);

    @Query("SELECT COALESCE(MAX(q.questionOrder), 0) FROM QuizQuestion q WHERE q.quiz.id = :quizId")
    int findMaxQuestionOrderByQuizId(UUID quizId);

    long countByQuizId(UUID quizId);

    long countByQuizIdAndActiveTrue(UUID quizId);
}
