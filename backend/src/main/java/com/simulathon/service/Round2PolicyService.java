package com.simulathon.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.dto.Round2PolicyDto;
import com.simulathon.dto.UpdateRound2PolicyRequest;
import com.simulathon.entity.Admin;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseSubmissionPolicy;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.PhaseSubmissionPolicyRepository;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages admin-configurable submission upload policies (max size, max file count,
 * allowed extensions/MIME types, removal/replacement switches, and template links).
 */
@Service
public class Round2PolicyService {

    private static final Pattern EXTENSION_PATTERN = Pattern.compile("^[a-z0-9]{1,16}$");
    private static final Pattern MIME_PATTERN = Pattern.compile("^[a-z0-9!#$&^_.+-]+/[a-z0-9!#$&^_.+-]+$");
    private static final long MAX_OPERATIONAL_FILE_SIZE_BYTES = 512L * 1024L * 1024L;
    private static final int MAX_OPERATIONAL_FILE_COUNT = 200;

    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
        "exe", "dll", "bat", "cmd", "com", "msi", "scr", "pif",
        "sh", "bash", "zsh", "ps1", "vbs", "vbe", "js", "jse",
        "jar", "class", "hta", "cpl", "reg", "apk", "deb", "rpm"
    );

    private static final Set<String> BLOCKED_MIME_TYPES = Set.of(
        "application/x-msdownload",
        "application/x-dosexec",
        "application/x-msdos-program",
        "application/x-executable",
        "application/x-sh",
        "application/x-csh",
        "text/javascript",
        "application/javascript",
        "application/x-bat"
    );

    private final CompetitionPhaseRepository phaseRepository;
    private final PhaseSubmissionPolicyRepository policyRepository;
    private final ObjectMapper objectMapper;

    public Round2PolicyService(
        CompetitionPhaseRepository phaseRepository,
        PhaseSubmissionPolicyRepository policyRepository,
        ObjectMapper objectMapper
    ) {
        this.phaseRepository = phaseRepository;
        this.policyRepository = policyRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PhaseSubmissionPolicy getOrCreateRound2PolicyEntity() {
        CompetitionPhase round2 = phaseRepository.findByPhaseCode(PhaseCode.ROUND_2)
            .orElseThrow(() -> new ResourceNotFoundException("Competition phase ROUND_2 is not configured"));
        return policyRepository.findByPhaseId(round2.getId())
            .orElseGet(() -> {
                PhaseSubmissionPolicy created = new PhaseSubmissionPolicy();
                created.setPhase(round2);
                return policyRepository.saveAndFlush(created);
            });
    }

    /**
     * Fetches the persisted upload policy for the given competition phase.
     * Note that time-window schedule checks ({@code startAt}/{@code endAt} and
     * {@code submissionOpenAt}/{@code submissionDeadlineAt}) live on {@code CompetitionPhase}
     * and are enforced by {@link Round2AuthorizationService#resolveWindowLockReason}.
     */
    @Transactional(readOnly = true)
    public PhaseSubmissionPolicy getPolicyOrThrow(CompetitionPhase phase) {
        if (phase == null || phase.getId() == null) {
            throw new ResourceNotFoundException("Competition phase is not configured");
        }
        return policyRepository.findByPhaseId(phase.getId())
            .orElseThrow(() -> new ResourceNotFoundException(
                "Upload policy is not configured for phase " + phase.getPhaseCode()
                    + ". Please initialize or save the Round 2 upload policy in Admin settings."
            ));
    }

    @Transactional
    public Round2PolicyDto getRound2Policy() {
        return toDto(getOrCreateRound2PolicyEntity());
    }

    @Transactional
    public Round2PolicyDto updateRound2Policy(UpdateRound2PolicyRequest request, Admin admin) {
        if (request.maxFileSizeBytes() < 1024L) {
            throw new QuizDomainException("Maximum individual file size must be at least 1024 bytes");
        }
        if (request.maxFileSizeBytes() > MAX_OPERATIONAL_FILE_SIZE_BYTES) {
            throw new QuizDomainException("Maximum individual file size must not exceed 512 MB");
        }
        if (request.maxFilesPerTeam() < 1 || request.maxFilesPerTeam() > MAX_OPERATIONAL_FILE_COUNT) {
            throw new QuizDomainException(
                "Maximum files per team must be between 1 and " + MAX_OPERATIONAL_FILE_COUNT
            );
        }

        List<String> normalizedExtensions = normalizeExtensions(request.allowedExtensions());
        List<String> normalizedMimeTypes = normalizeMimeTypes(request.allowedMimeTypes());

        String templateName = trimToNull(request.prescribedTemplateName());
        String templateUrl = trimToNull(request.prescribedTemplateUrl());
        if (templateUrl != null
            && !templateUrl.toLowerCase(Locale.ROOT).startsWith("https://")
            && !templateUrl.toLowerCase(Locale.ROOT).startsWith("http://")) {
            throw new QuizDomainException("Prescribed template URL must start with http:// or https://");
        }

        PhaseSubmissionPolicy policy = getOrCreateRound2PolicyEntity();
        policy.setMaxFileSizeBytes(request.maxFileSizeBytes());
        policy.setMaxFilesPerTeam(request.maxFilesPerTeam());
        policy.setAllowedExtensionsJson(writeStringList(normalizedExtensions));
        policy.setAllowedMimeTypesJson(writeStringList(normalizedMimeTypes));
        policy.setUploadsEnabled(request.uploadsEnabled());
        policy.setAllowFileRemoval(request.allowFileRemoval());
        policy.setAllowFileReplacement(request.allowFileReplacement());
        policy.setPrescribedTemplateName(templateName);
        policy.setPrescribedTemplateUrl(templateUrl);
        policy.setUpdatedByAdmin(admin);

        PhaseSubmissionPolicy saved = policyRepository.saveAndFlush(policy);
        return toDto(saved);
    }

    public Round2PolicyDto toDto(PhaseSubmissionPolicy policy) {
        return new Round2PolicyDto(
            policy.getId(),
            policy.getPhase().getPhaseCode(),
            policy.getMaxFileSizeBytes(),
            policy.getMaxFilesPerTeam(),
            parseStringList(policy.getAllowedExtensionsJson()),
            parseStringList(policy.getAllowedMimeTypesJson()),
            policy.isUploadsEnabled(),
            policy.isAllowFileRemoval(),
            policy.isAllowFileReplacement(),
            policy.getPrescribedTemplateName(),
            policy.getPrescribedTemplateUrl(),
            policy.getUpdatedAt()
        );
    }

    public List<String> parseExtensions(PhaseSubmissionPolicy policy) {
        return parseStringList(policy.getAllowedExtensionsJson());
    }

    public List<String> parseMimeTypes(PhaseSubmissionPolicy policy) {
        return parseStringList(policy.getAllowedMimeTypesJson());
    }

    private List<String> normalizeExtensions(List<String> rawExtensions) {
        if (rawExtensions == null || rawExtensions.isEmpty()) {
            throw new QuizDomainException("At least one allowed file extension is required");
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String raw : rawExtensions) {
            if (raw == null) continue;
            String ext = raw.trim().toLowerCase(Locale.ROOT);
            while (ext.startsWith(".")) {
                ext = ext.substring(1);
            }
            if (ext.isEmpty()) continue;
            if (!EXTENSION_PATTERN.matcher(ext).matches()) {
                throw new QuizDomainException("Invalid file extension format: " + raw);
            }
            if (BLOCKED_EXTENSIONS.contains(ext)) {
                throw new QuizDomainException("Executable or unsafe extension cannot be permitted: ." + ext);
            }
            normalized.add(ext);
        }
        if (normalized.isEmpty()) {
            throw new QuizDomainException("At least one valid allowed file extension is required");
        }
        return new ArrayList<>(normalized);
    }

    private List<String> normalizeMimeTypes(List<String> rawMimeTypes) {
        if (rawMimeTypes == null || rawMimeTypes.isEmpty()) {
            throw new QuizDomainException("At least one allowed MIME type is required");
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String raw : rawMimeTypes) {
            if (raw == null) continue;
            String mime = raw.trim().toLowerCase(Locale.ROOT);
            int semicolonIdx = mime.indexOf(';');
            if (semicolonIdx >= 0) {
                mime = mime.substring(0, semicolonIdx).trim();
            }
            if (mime.isEmpty()) continue;
            if ("*/*".equals(mime) || mime.endsWith("/*") || !MIME_PATTERN.matcher(mime).matches()) {
                throw new QuizDomainException("Invalid or wildcard MIME type is not allowed: " + raw);
            }
            if (BLOCKED_MIME_TYPES.contains(mime)) {
                throw new QuizDomainException("Executable or script MIME type cannot be permitted: " + mime);
            }
            normalized.add(mime);
        }
        if (normalized.isEmpty()) {
            throw new QuizDomainException("At least one valid allowed MIME type is required");
        }
        return new ArrayList<>(normalized);
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to deserialize submission policy list", ex);
        }
    }

    private String writeStringList(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to serialize submission policy list", ex);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
