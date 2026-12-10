package com.simulathon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record InitiateRound2UploadRequest(
    @NotBlank(message = "Filename is required")
    @Size(max = 255, message = "Filename must not exceed 255 characters")
    String filename,

    @NotNull(message = "Expected file size in bytes is required")
    @Positive(message = "File size must be positive")
    Long expectedSizeBytes,

    @Size(max = 150, message = "Declared MIME type must not exceed 150 characters")
    String declaredMimeType,

    /**
     * Optional client-reported SHA-256 hex digest (untrusted metadata; not verified across chunked streams).
     */
    @Size(max = 64, message = "SHA-256 checksum must not exceed 64 characters")
    @Pattern(
        regexp = "^$|^[0-9a-fA-F]{64}$",
        message = "SHA-256 checksum must be a 64-character hexadecimal string"
    )
    String sha256Checksum,

    UUID replacesFileId,

    @Size(max = 128, message = "Idempotency key must not exceed 128 characters")
    String idempotencyKey
) {
}
