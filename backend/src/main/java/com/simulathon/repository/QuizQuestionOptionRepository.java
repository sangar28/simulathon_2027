package com.simulathon.repository;

import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.QuizQuestionOption;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizQuestionOptionRepository extends JpaRepository<QuizQuestionOption, UUID> {

    List<QuizQuestionOption> findByQuestionIdOrderByOptionOrderAsc(UUID questionId);

    Optional<QuizQuestionOption> findByQuestionIdAndOptionLabel(UUID questionId, OptionLabel optionLabel);

    Optional<QuizQuestionOption> findByQuestionIdAndIsCorrectTrue(UUID questionId);

    long countByQuestionIdAndIsCorrectTrue(UUID questionId);
}
