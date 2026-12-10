package com.simulathon.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdateRound2PolicyRequest(
    @NotNull(message = "Maximum individual file size is required")
    @Positive(message = "Maximum individual file size must be positive")
    Long maxFileSizeBytes,

    @NotNull(message = "Maximum files per team is required")
    @Positive(message = "Maximum files per team must be positive")
    Integer maxFilesPerTeam,

    @NotEmpty(message = "At least one allowed file extension is required")
    List<@Size(max = 32) String> allowedExtensions,

    @NotEmpty(message = "At least one allowed MIME type is required")
    List<@Size(max = 150) String> allowedMimeTypes,

    @NotNull(message = "Uploads enabled flag is required")
    Boolean uploadsEnabled,

    @NotNull(message = "File removal setting is required")
    Boolean allowFileRemoval,

    @NotNull(message = "File replacement setting is required")
    Boolean allowFileReplacement,

    @Size(max = 255, message = "Prescribed template name must not exceed 255 characters")
    String prescribedTemplateName,

    @Size(max = 1000, message = "Prescribed template URL must not exceed 1000 characters")
    String prescribedTemplateUrl
) {
}
