package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.entity.PhaseSubmissionPolicy;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.service.SubmissionFileValidationService.SanitizedFileDescriptor;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SubmissionFileValidationServiceTest {

    @Mock
    private com.simulathon.repository.CompetitionPhaseRepository phaseRepository;

    @Mock
    private com.simulathon.repository.PhaseSubmissionPolicyRepository policyRepository;

    private SubmissionFileValidationService validationService;
    private PhaseSubmissionPolicy policy;

    @BeforeEach
    void setUp() {
        Round2PolicyService policyService = new Round2PolicyService(
            phaseRepository,
            policyRepository,
            new ObjectMapper()
        );
        validationService = new SubmissionFileValidationService(policyService);
        policy = new PhaseSubmissionPolicy();
        policy.setMaxFileSizeBytes(10L * 1024L * 1024L);
        policy.setMaxFilesPerTeam(5);
    }

    @Test
    void rejectsPathTraversalExecutableExtensionsAndDisallowedMimeTypes() {
        assertThatThrownBy(() ->
            validationService.sanitizeAndValidateMetadata("../secret.pdf", "application/pdf", 1024, policy)
        ).isInstanceOf(QuizDomainException.class);

        assertThatThrownBy(() ->
            validationService.sanitizeAndValidateMetadata("payload.exe", "application/x-msdownload", 1024, policy)
        ).isInstanceOf(QuizDomainException.class);

        assertThatThrownBy(() ->
            validationService.sanitizeAndValidateMetadata("diagram.pdf", "application/x-msdownload", 1024, policy)
        ).isInstanceOf(QuizDomainException.class);

        assertThatThrownBy(() ->
            validationService.sanitizeAndValidateMetadata("oversize.pdf", "application/pdf", 20L * 1024L * 1024L, policy)
        ).isInstanceOf(QuizDomainException.class);
    }

    @Test
    void detectsDisguisedExecutableMagicBytesEvenWithPdfExtension() {
        byte[] fakePdfExe = new byte[] {'M', 'Z', 0x00, 0x01, 0x02};
        assertThatThrownBy(() ->
            validationService.inspectFirstChunkSignature("pdf", "application/pdf", fakePdfExe, fakePdfExe.length, policy)
        ).isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("executable");

        byte[] elfHeader = new byte[] {0x7F, 'E', 'L', 'F', 0x02};
        assertThatThrownBy(() ->
            validationService.inspectFirstChunkSignature("stl", "model/stl", elfHeader, elfHeader.length, policy)
        ).isInstanceOf(QuizDomainException.class);
    }

    @Test
    void validatesValidPdfPngAndStepSignatures() {
        SanitizedFileDescriptor pdfDesc = validationService.sanitizeAndValidateMetadata(
            "Thermal Analysis Report.pdf",
            "application/pdf",
            2048,
            policy
        );
        assertThat(pdfDesc.extension()).isEqualTo("pdf");
        byte[] pdfBytes = "%PDF-1.7\n...".getBytes(StandardCharsets.ISO_8859_1);
        assertThat(
            validationService.inspectFirstChunkSignature("pdf", "application/pdf", pdfBytes, pdfBytes.length, policy)
        ).isEqualTo("application/pdf");

        byte[] pngBytes = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        assertThat(
            validationService.inspectFirstChunkSignature("png", "image/png", pngBytes, pngBytes.length, policy)
        ).isEqualTo("image/png");

        byte[] stepBytes = "ISO-10303-21;\nHEADER;".getBytes(StandardCharsets.ISO_8859_1);
        assertThat(
            validationService.inspectFirstChunkSignature("step", "application/octet-stream", stepBytes, stepBytes.length, policy)
        ).isEqualTo("application/step");
    }

    @Test
    void validatesAsciiAndBinaryStlSignaturesWhileRejectingInvalidPayloads() {
        byte[] asciiStl = "solid cube\n  facet normal 0 0 1\n  endfacet\nendsolid cube\n"
            .getBytes(StandardCharsets.ISO_8859_1);
        assertThat(
            validationService.inspectFirstChunkSignature(
                "stl", "model/stl", asciiStl, asciiStl.length, asciiStl.length, policy
            )
        ).isEqualTo("model/stl");

        // Binary STL: 80-byte header + 4-byte LE triangle count (2) + 2*50 bytes = 184 bytes total
        byte[] binaryStl = new byte[184];
        byte[] header = "Exported Binary CAD Mesh".getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(header, 0, binaryStl, 0, header.length);
        binaryStl[80] = 0x02;
        binaryStl[81] = 0x00;
        binaryStl[82] = 0x00;
        binaryStl[83] = 0x00;
        assertThat(
            validationService.inspectFirstChunkSignature(
                "stl", "application/octet-stream", binaryStl, binaryStl.length, 184L, policy
            )
        ).isEqualTo("model/stl");

        // Reject arbitrary non-STL payload with wrong binary size equation and no 'solid' ASCII header
        byte[] fakeStl = "<html>not a 3d mesh model payload</html>".getBytes(StandardCharsets.ISO_8859_1);
        assertThatThrownBy(() ->
            validationService.inspectFirstChunkSignature(
                "stl", "model/stl", fakeStl, fakeStl.length, fakeStl.length, policy
            )
        ).isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("STL");

        // Reject binary STL whose declared size does not match 84 + 50 * triangleCount
        assertThatThrownBy(() ->
            validationService.inspectFirstChunkSignature(
                "stl", "model/stl", binaryStl, binaryStl.length, 190L, policy
            )
        ).isInstanceOf(QuizDomainException.class);
    }
}
