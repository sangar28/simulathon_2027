package com.simulathon.repository;

import com.simulathon.entity.QuizAttemptAnswer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizAttemptAnswerRepository extends JpaRepository<QuizAttemptAnswer, UUID> {

    List<QuizAttemptAnswer> findByAttemptIdOrderByDisplayOrderAsc(UUID attemptId);

    @EntityGraph(attributePaths = {"question", "question.options", "selectedOption"})
    List<QuizAttemptAnswer> findWithDetailsByAttemptIdOrderByDisplayOrderAsc(UUID attemptId);

    Optional<QuizAttemptAnswer> findByAttemptIdAndQuestionId(UUID attemptId, UUID questionId);

    long countByAttemptIdAndSelectedOptionIsNotNull(UUID attemptId);
}
