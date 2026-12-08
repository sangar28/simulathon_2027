package com.simulathon.dto;

import com.simulathon.entity.OptionLabel;
import java.util.UUID;

/**
 * Participant-facing MCQ option DTO. Intentionally excludes any correct-answer indicator.
 */
public record ParticipantQuizOptionDto(
    UUID id,
    OptionLabel optionLabel,
    String optionText
) {
}
