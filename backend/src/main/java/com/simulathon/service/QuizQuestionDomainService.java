package com.simulathon.service;

import com.simulathon.dto.ParticipantQuizOptionDto;
import com.simulathon.dto.ParticipantQuizQuestionDto;
import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.QuestionType;
import com.simulathon.entity.QuizAttemptAnswer;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.exception.QuizDomainException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Validates MCQ question structure, enforces duplicate-detection hashing,
 * and maps questions to participant-safe DTOs without exposing correct answers.
 */
@Service
public class QuizQuestionDomainService {

    private static final HexFormat HEX = HexFormat.of();

    public void validateSingleChoiceQuestion(QuizQuestion question) {
        if (question == null) {
            throw new QuizDomainException("Question must not be null");
        }
        if (question.getQuestionType() != QuestionType.SINGLE_CHOICE) {
            throw new QuizDomainException("Only SINGLE_CHOICE MCQs are supported");
        }
        if (question.getQuestionText() == null || question.getQuestionText().isBlank()) {
            throw new QuizDomainException("Question text is required");
        }
        if (question.getMarks() == null || question.getMarks().compareTo(BigDecimal.ZERO) <= 0) {
            throw new QuizDomainException("Question marks must be positive");
        }
        if (question.getNegativeMarks() == null || question.getNegativeMarks().compareTo(BigDecimal.ZERO) < 0) {
            throw new QuizDomainException("Question negative marks cannot be negative");
        }

        List<QuizQuestionOption> options = question.getOptions();
        if (options == null || options.size() != 4) {
            throw new QuizDomainException("Each single-choice question must have exactly 4 options (A, B, C, D)");
        }

        EnumSet<OptionLabel> seenLabels = EnumSet.noneOf(OptionLabel.class);
        Set<String> seenTexts = new HashSet<>();
        int correctCount = 0;

        for (QuizQuestionOption option : options) {
            if (option == null || option.getOptionLabel() == null) {
                throw new QuizDomainException("Option label is required");
            }
            if (!seenLabels.add(option.getOptionLabel())) {
                throw new QuizDomainException("Duplicate option label: " + option.getOptionLabel());
            }
            if (option.getOptionText() == null || option.getOptionText().isBlank()) {
                throw new QuizDomainException("Option " + option.getOptionLabel() + " text must not be blank");
            }
            String normalizedText = normalizeText(option.getOptionText());
            if (!seenTexts.add(normalizedText)) {
                throw new QuizDomainException("Options within a question must have distinct text");
            }
            if (option.isCorrect()) {
                correctCount++;
            }
        }

        if (seenLabels.size() != 4) {
            throw new QuizDomainException("Options A, B, C, and D must all be present");
        }
        if (correctCount != 1) {
            throw new QuizDomainException("Single-choice question must have exactly one correct option");
        }
    }

    public String computeQuestionHash(String questionText) {
        String normalized = normalizeText(questionText);
        if (normalized.isEmpty()) {
            throw new QuizDomainException("Question text cannot be blank when computing hash");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(normalized.getBytes(StandardCharsets.UTF_8));
            return HEX.formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    public ParticipantQuizQuestionDto toParticipantQuestionDto(QuizAttemptAnswer answer) {
        if (answer == null || answer.getQuestion() == null) {
            throw new QuizDomainException("Attempt answer and question are required");
        }
        QuizQuestion question = answer.getQuestion();
        Map<OptionLabel, QuizQuestionOption> optionsByLabel = new HashMap<>();
        for (QuizQuestionOption option : question.getOptions()) {
            optionsByLabel.put(option.getOptionLabel(), option);
        }

        List<ParticipantQuizOptionDto> orderedOptions = new ArrayList<>(4);
        for (String token : answer.getOptionOrder().split(",")) {
            OptionLabel label = OptionLabel.valueOf(token.trim());
            QuizQuestionOption option = optionsByLabel.get(label);
            if (option != null) {
                orderedOptions.add(new ParticipantQuizOptionDto(
                    option.getId(),
                    option.getOptionLabel(),
                    option.getOptionText()
                ));
            }
        }

        return new ParticipantQuizQuestionDto(
            question.getId(),
            answer.getDisplayOrder(),
            question.getCategory(),
            question.getQuestionType(),
            question.getQuestionText(),
            question.getMarks(),
            question.getNegativeMarks(),
            orderedOptions,
            answer.getSelectedOption() != null ? answer.getSelectedOption().getId() : null
        );
    }

    private String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
