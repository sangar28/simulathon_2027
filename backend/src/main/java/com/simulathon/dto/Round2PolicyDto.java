package com.simulathon.dto;

import com.simulathon.entity.PhaseCode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record Round2PolicyDto(
    UUID id,
    PhaseCode phaseCode,
    long maxFileSizeBytes,
    int maxFilesPerTeam,
    List<String> allowedExtensions,
    List<String> allowedMimeTypes,
    boolean uploadsEnabled,
    boolean allowFileRemoval,
    boolean allowFileReplacement,
    String prescribedTemplateName,
    String prescribedTemplateUrl,
    OffsetDateTime updatedAt
) {
}
