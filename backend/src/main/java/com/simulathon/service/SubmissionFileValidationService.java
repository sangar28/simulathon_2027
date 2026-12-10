package com.simulathon.service;

import com.simulathon.entity.PhaseSubmissionPolicy;
import com.simulathon.exception.QuizDomainException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Performs server-side filename sanitization, extension/MIME validation against the active
 * Round 2 policy, and first-chunk magic-byte / signature inspection to block disguised executables.
 */
@Service
public class SubmissionFileValidationService {

    private static final Pattern SAFE_CHAR_PATTERN = Pattern.compile("[^A-Za-z0-9._ -]");
    private static final Set<String> DANGEROUS_EXTENSIONS = Set.of(
        "exe", "dll", "bat", "cmd", "com", "msi", "scr", "pif",
        "sh", "bash", "zsh", "ps1", "vbs", "vbe", "js", "jse",
        "jar", "class", "hta", "cpl", "reg", "apk", "deb", "rpm"
    );
    private static final Set<String> PREVIEWABLE_EXTENSIONS = Set.of("pdf", "png", "jpg", "jpeg");
    private static final Set<String> CAD_TEXT_OR_BINARY_EXTENSIONS = Set.of("step", "stp", "stl", "iges", "igs");

    private final Round2PolicyService policyService;

    public SubmissionFileValidationService(Round2PolicyService policyService) {
        this.policyService = policyService;
    }

    public SanitizedFileDescriptor sanitizeAndValidateMetadata(
        String rawFilename,
        String declaredMimeType,
        long expectedSizeBytes,
        PhaseSubmissionPolicy policy
    ) {
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new QuizDomainException("Filename is required");
        }
        if (rawFilename.contains("..") || rawFilename.contains("/") || rawFilename.contains("\\") || rawFilename.indexOf('\0') >= 0) {
            throw new QuizDomainException("Invalid filename: path traversal characters are not permitted");
        }

        String sanitized = SAFE_CHAR_PATTERN.matcher(rawFilename.trim()).replaceAll("_").trim();
        while (sanitized.startsWith(".")) {
            sanitized = sanitized.substring(1).trim();
        }
        if (sanitized.isEmpty() || ".".equals(sanitized) || "..".equals(sanitized)) {
            throw new QuizDomainException("Filename is invalid after sanitization");
        }

        int dotIdx = sanitized.lastIndexOf('.');
        if (dotIdx <= 0 || dotIdx == sanitized.length() - 1) {
            throw new QuizDomainException("Uploaded file must include a valid file extension");
        }
        String extension = sanitized.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
        if (DANGEROUS_EXTENSIONS.contains(extension)) {
            throw new QuizDomainException("Executable or script files (." + extension + ") are not permitted");
        }

        if (sanitized.length() > 200) {
            String base = sanitized.substring(0, Math.min(dotIdx, 180));
            sanitized = base + "." + extension;
        }

        if (expectedSizeBytes <= 0) {
            throw new QuizDomainException("File size must be greater than zero");
        }
        if (expectedSizeBytes > policy.getMaxFileSizeBytes()) {
            throw new QuizDomainException(
                "File exceeds the configured maximum individual file size of " + formatMb(policy.getMaxFileSizeBytes())
            );
        }

        List<String> allowedExtensions = policyService.parseExtensions(policy);
        if (!allowedExtensions.contains(extension)) {
            throw new QuizDomainException(
                "File extension ." + extension + " is not permitted by the current Round 2 upload policy"
            );
        }

        List<String> allowedMimeTypes = policyService.parseMimeTypes(policy);
        String normalizedDeclaredMime = normalizeMime(declaredMimeType);
        if (normalizedDeclaredMime != null && !allowedMimeTypes.contains(normalizedDeclaredMime)) {
            throw new QuizDomainException(
                "MIME type '" + normalizedDeclaredMime + "' is not permitted by the current Round 2 upload policy"
            );
        }
        if (normalizedDeclaredMime == null && !CAD_TEXT_OR_BINARY_EXTENSIONS.contains(extension)) {
            // Fall back safely to expected MIME for this extension if allowed
            String inferred = inferStandardMime(extension);
            if (inferred == null || !allowedMimeTypes.contains(inferred)) {
                throw new QuizDomainException("Unable to validate MIME type for ." + extension);
            }
            normalizedDeclaredMime = inferred;
        }

        String effectiveMime = normalizedDeclaredMime != null ? normalizedDeclaredMime : "application/octet-stream";
        return new SanitizedFileDescriptor(sanitized, extension, effectiveMime);
    }

    public String inspectFirstChunkSignature(
        String extension,
        String declaredMimeType,
        byte[] chunkData,
        int length,
        PhaseSubmissionPolicy policy
    ) {
        return inspectFirstChunkSignature(
            extension,
            declaredMimeType,
            chunkData,
            length,
            chunkData != null ? Math.max(length, 0) : 0L,
            policy
        );
    }

    public String inspectFirstChunkSignature(
        String extension,
        String declaredMimeType,
        byte[] chunkData,
        int length,
        long expectedSizeBytes,
        PhaseSubmissionPolicy policy
    ) {
        if (chunkData == null || length <= 0) {
            throw new QuizDomainException("Uploaded chunk is empty");
        }

        if (isDangerousExecutableMagic(chunkData, length)) {
            throw new QuizDomainException("File rejected: executable binary or script signature detected");
        }

        String detectedMime = detectMimeFromSignature(extension, chunkData, length, expectedSizeBytes);
        List<String> allowedMimeTypes = policyService.parseMimeTypes(policy);

        if (detectedMime != null && !allowedMimeTypes.contains(detectedMime)) {
            // For CAD formats browsers often tag STEP/STL as application/octet-stream; allow if either detected MIME or octet-stream (when CAD) is allowed
            boolean cadFallbackAllowed = CAD_TEXT_OR_BINARY_EXTENSIONS.contains(extension)
                && allowedMimeTypes.contains("application/octet-stream");
            if (!cadFallbackAllowed) {
                throw new QuizDomainException(
                    "Detected file content (" + detectedMime + ") is not permitted by the active upload policy"
                );
            }
        }

        if (detectedMime != null) {
            return detectedMime;
        }
        String normalizedDeclared = normalizeMime(declaredMimeType);
        return normalizedDeclared != null ? normalizedDeclared : "application/octet-stream";
    }

    public boolean isPreviewable(String extension, String detectedMimeType) {
        String ext = extension != null ? extension.toLowerCase(Locale.ROOT) : "";
        if (PREVIEWABLE_EXTENSIONS.contains(ext)) {
            return true;
        }
        String mime = detectedMimeType != null ? detectedMimeType.toLowerCase(Locale.ROOT) : "";
        return "application/pdf".equals(mime) || "image/png".equals(mime) || "image/jpeg".equals(mime);
    }

    private String detectMimeFromSignature(String extension, byte[] bytes, int length, long expectedSizeBytes) {
        String ext = extension.toLowerCase(Locale.ROOT);
        switch (ext) {
            case "pdf" -> {
                String header = new String(bytes, 0, Math.min(length, 64), StandardCharsets.ISO_8859_1);
                if (!header.contains("%PDF-")) {
                    throw new QuizDomainException("File content does not match a valid PDF signature (%PDF-)");
                }
                return "application/pdf";
            }
            case "png" -> {
                if (!startsWith(bytes, length, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
                    throw new QuizDomainException("File content does not match a valid PNG image signature");
                }
                return "image/png";
            }
            case "jpg", "jpeg" -> {
                if (!startsWith(bytes, length, 0xFF, 0xD8, 0xFF)) {
                    throw new QuizDomainException("File content does not match a valid JPEG image signature");
                }
                return "image/jpeg";
            }
            case "zip", "docx", "xlsx", "pptx" -> {
                boolean isZip = startsWith(bytes, length, 0x50, 0x4B, 0x03, 0x04)
                    || startsWith(bytes, length, 0x50, 0x4B, 0x05, 0x06);
                if (!isZip) {
                    throw new QuizDomainException("File content does not match a valid ZIP/OOXML archive signature");
                }
                return inferStandardMime(ext);
            }
            case "doc", "xls", "ppt" -> {
                if (!startsWith(bytes, length, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1)) {
                    throw new QuizDomainException("File content does not match a valid Office document signature");
                }
                return inferStandardMime(ext);
            }
            case "step", "stp" -> {
                String head = new String(bytes, 0, Math.min(length, 512), StandardCharsets.ISO_8859_1);
                if (!head.contains("ISO-10303-21")) {
                    throw new QuizDomainException("STEP CAD file must begin with an ISO-10303-21 header");
                }
                return "application/step";
            }
            case "iges", "igs" -> {
                if (containsControlBytesExceptWhitespace(bytes, Math.min(length, 512))) {
                    throw new QuizDomainException("IGES CAD file contains invalid binary control bytes");
                }
                return "model/iges";
            }
            case "stl" -> {
                if (length < 15) {
                    throw new QuizDomainException("STL file is too short to be valid");
                }
                if (isValidBinaryStl(bytes, length, expectedSizeBytes) || isValidAsciiStl(bytes, length)) {
                    return "model/stl";
                }
                throw new QuizDomainException("File content does not match a valid ASCII or binary STL 3D model");
            }
            default -> {
                return inferStandardMime(ext);
            }
        }
    }

    private static boolean isDangerousExecutableMagic(byte[] bytes, int length) {
        // PE executable (MZ), ELF, Mach-O, Java class, Shebang (#!)
        return startsWith(bytes, length, 0x4D, 0x5A)
            || startsWith(bytes, length, 0x7F, 0x45, 0x4C, 0x46)
            || startsWith(bytes, length, 0xFE, 0xED, 0xFA, 0xCE)
            || startsWith(bytes, length, 0xFE, 0xED, 0xFA, 0xCF)
            || startsWith(bytes, length, 0xCF, 0xFA, 0xED, 0xFE)
            || startsWith(bytes, length, 0xCA, 0xFE, 0xBA, 0xBE)
            || startsWith(bytes, length, 0x23, 0x21);
    }

    private static boolean containsControlBytesExceptWhitespace(byte[] bytes, int len) {
        for (int i = 0; i < len; i++) {
            int b = bytes[i] & 0xFF;
            if (b == 0 || (b < 0x20 && b != '\r' && b != '\n' && b != '\t')) {
                return true;
            }
        }
        return false;
    }

    private static boolean isValidBinaryStl(byte[] bytes, int length, long expectedSizeBytes) {
        if (length < 84 || expectedSizeBytes < 84) {
            return false;
        }
        long triangleCount = ((long) (bytes[80] & 0xFF))
            | (((long) (bytes[81] & 0xFF)) << 8)
            | (((long) (bytes[82] & 0xFF)) << 16)
            | (((long) (bytes[83] & 0xFF)) << 24);
        long computedSize = 84L + triangleCount * 50L;
        return computedSize == expectedSizeBytes;
    }

    private static boolean isValidAsciiStl(byte[] bytes, int length) {
        int inspectLen = Math.min(length, 4096);
        if (containsControlBytesExceptWhitespace(bytes, inspectLen)) {
            return false;
        }
        String head = new String(bytes, 0, Math.min(length, 512), StandardCharsets.ISO_8859_1).trim();
        if (head.length() < 5 || !head.regionMatches(true, 0, "solid", 0, 5)) {
            return false;
        }
        if (head.length() == 5) {
            return true;
        }
        char next = head.charAt(5);
        return Character.isWhitespace(next);
    }

    private static boolean startsWith(byte[] bytes, int length, int... magic) {
        if (length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if ((bytes[i] & 0xFF) != magic[i]) {
                return false;
            }
        }
        return true;
    }

    private static String normalizeMime(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) {
            return null;
        }
        String normalized = mimeType.trim().toLowerCase(Locale.ROOT);
        int semicolonIdx = normalized.indexOf(';');
        if (semicolonIdx >= 0) {
            normalized = normalized.substring(0, semicolonIdx).trim();
        }
        return normalized.isEmpty() ? null : normalized;
    }

    private static String inferStandardMime(String ext) {
        return switch (ext) {
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "zip" -> "application/zip";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case "doc" -> "application/msword";
            case "xls" -> "application/vnd.ms-excel";
            case "ppt" -> "application/vnd.ms-powerpoint";
            case "step", "stp" -> "application/step";
            case "stl" -> "model/stl";
            case "iges", "igs" -> "model/iges";
            default -> null;
        };
    }

    private static String formatMb(long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", mb);
    }

    public record SanitizedFileDescriptor(
        String sanitizedFilename,
        String extension,
        String declaredMimeType
    ) {
    }
}
