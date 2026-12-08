package com.simulathon.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.config.QuizProperties;
import com.simulathon.dto.QuizImportPreviewResponse;
import com.simulathon.dto.QuizImportPreviewResponse.PreviewRowDto;
import com.simulathon.dto.QuizImportPreviewResponse.ValidationErrorDto;
import com.simulathon.dto.QuizImportSummaryResponse;
import com.simulathon.entity.Admin;
import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.QuestionType;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizImport;
import com.simulathon.entity.QuizImportStatus;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.exception.InvalidCredentialsException;
import com.simulathon.exception.QuizConflictException;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.exception.ResourceNotFoundException;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizImportRepository;
import com.simulathon.repository.QuizQuestionRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.security.AuthenticatedUser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Handles secure `.xlsx` template generation, two-step upload/validation preview,
 * and idempotent transactional confirmation for Round 1 MCQ question imports.
 */
@Service
public class QuizExcelImportService {

    public static final String TEMPLATE_FILENAME = "thiran-2027-quiz-question-template.xlsx";
    public static final List<String> TEMPLATE_HEADERS = List.of(
        "Question",
        "Option A",
        "Option B",
        "Option C",
        "Option D",
        "Correct Option",
        "Marks",
        "Negative Marks",
        "Category"
    );

    private static final Logger log = LoggerFactory.getLogger(QuizExcelImportService.class);
    private static final HexFormat HEX = HexFormat.of();
    private static final byte[] ZIP_MAGIC_BYTES = new byte[] {0x50, 0x4B, 0x03, 0x04};
    private static final String XLSX_CONTENT_TYPE =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        XLSX_CONTENT_TYPE,
        "application/octet-stream",
        "application/zip"
    );

    private final QuizRepository quizRepository;
    private final QuizImportRepository quizImportRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AdminRepository adminRepository;
    private final QuizQuestionDomainService questionDomainService;
    private final QuizProperties quizProperties;
    private final ObjectMapper objectMapper;
    private final Clock utcClock;

    public QuizExcelImportService(
        QuizRepository quizRepository,
        QuizImportRepository quizImportRepository,
        QuizQuestionRepository quizQuestionRepository,
        QuizAttemptRepository quizAttemptRepository,
        AdminRepository adminRepository,
        QuizQuestionDomainService questionDomainService,
        QuizProperties quizProperties,
        ObjectMapper objectMapper,
        Clock utcClock
    ) {
        this.quizRepository = quizRepository;
        this.quizImportRepository = quizImportRepository;
        this.quizQuestionRepository = quizQuestionRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.adminRepository = adminRepository;
        this.questionDomainService = questionDomainService;
        this.quizProperties = quizProperties;
        this.objectMapper = objectMapper;
        this.utcClock = utcClock;
    }

    public byte[] generateTemplateWorkbook() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            Sheet questionsSheet = workbook.createSheet("Questions");
            CellStyle headerStyle = createHeaderStyle(workbook);

            Row headerRow = questionsSheet.createRow(0);
            for (int col = 0; col < TEMPLATE_HEADERS.size(); col++) {
                Cell cell = headerRow.createCell(col);
                cell.setCellValue(TEMPLATE_HEADERS.get(col));
                cell.setCellStyle(headerStyle);
                questionsSheet.setColumnWidth(col, col == 0 ? 44 * 256 : 24 * 256);
            }
            questionsSheet.createFreezePane(0, 1);

            DataValidationHelper validationHelper = questionsSheet.getDataValidationHelper();
            DataValidationConstraint correctOptionConstraint =
                validationHelper.createExplicitListConstraint(new String[] {"A", "B", "C", "D"});
            CellRangeAddressList correctOptionRange =
                new CellRangeAddressList(1, quizProperties.getImportSettings().getMaxRows(), 5, 5);
            DataValidation validation =
                validationHelper.createValidation(correctOptionConstraint, correctOptionRange);
            validation.setShowErrorBox(true);
            questionsSheet.addValidationData(validation);

            Sheet instructionsSheet = workbook.createSheet("Instructions");
            instructionsSheet.createRow(0).createCell(0)
                .setCellValue("THIRAN 2027 SIMULATHON - Round 1 Question Import Template");
            instructionsSheet.createRow(1).createCell(0)
                .setCellValue("1. Do not rename or reorder headers on the 'Questions' sheet.");
            instructionsSheet.createRow(2).createCell(0)
                .setCellValue("2. All 4 options (A, B, C, D) must be non-empty and distinct.");
            instructionsSheet.createRow(3).createCell(0)
                .setCellValue("3. Correct Option must be A, B, C, or D.");
            instructionsSheet.createRow(4).createCell(0)
                .setCellValue("4. Marks must be > 0. Negative Marks must be >= 0 (leave 0 or blank if disabled).");
            instructionsSheet.createRow(5).createCell(0)
                .setCellValue("5. Formulas, external links, and duplicate questions are rejected.");
            instructionsSheet.setColumnWidth(0, 80 * 256);

            workbook.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate Excel question template", ex);
        }
    }

    @Transactional
    public QuizImportPreviewResponse previewImport(
        UUID quizId,
        MultipartFile file,
        AuthenticatedUser adminUser
    ) {
        Admin admin = resolveAdmin(adminUser);
        Quiz quiz = quizRepository.findById(quizId)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));

        byte[] bytes = validateAndReadUpload(file);
        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        String contentType = resolveSafeContentType(file.getContentType());
        String sha256 = computeSha256(bytes);

        ParseOutcome outcome = parseAndValidateWorkbook(bytes, quiz);

        boolean validWorkbook = outcome.errors().isEmpty() && !outcome.previewRows().isEmpty();
        QuizImport quizImport = new QuizImport();
        quizImport.setQuiz(quiz);
        quizImport.setUploadedByAdmin(admin);
        quizImport.setOriginalFilename(originalFilename);
        quizImport.setContentType(contentType);
        quizImport.setFileSizeBytes(bytes.length);
        quizImport.setFileSha256(sha256);
        quizImport.setStatus(validWorkbook ? QuizImportStatus.VALIDATED : QuizImportStatus.VALIDATION_FAILED);
        quizImport.setTotalRows(outcome.totalRows());
        quizImport.setValidRows(outcome.validRows());
        quizImport.setInvalidRows(outcome.invalidRows());
        quizImport.setImportedCount(0);
        quizImport.setValidationErrorsJson(serializeJson(outcome.errors()));
        quizImport.setPreviewPayloadJson(validWorkbook ? serializeJson(outcome.previewRows()) : null);

        QuizImport saved = quizImportRepository.saveAndFlush(quizImport);
        log.info(
            "Admin {} previewed Excel import {} for quiz {} (status={}, totalRows={}, validRows={}, invalidRows={})",
            admin.getId(),
            saved.getId(),
            quizId,
            saved.getStatus(),
            saved.getTotalRows(),
            saved.getValidRows(),
            saved.getInvalidRows()
        );

        return new QuizImportPreviewResponse(
            saved.getId(),
            quiz.getId(),
            saved.getOriginalFilename(),
            saved.getFileSizeBytes(),
            saved.getFileSha256(),
            saved.getStatus(),
            validWorkbook,
            saved.getTotalRows(),
            saved.getValidRows(),
            saved.getInvalidRows(),
            outcome.errors(),
            outcome.previewRows(),
            saved.getCreatedAt()
        );
    }

    @Transactional
    public QuizImportSummaryResponse confirmImport(
        UUID quizId,
        UUID importId,
        AuthenticatedUser adminUser
    ) {
        Admin admin = resolveAdmin(adminUser);
        Quiz quiz = quizRepository.findById(quizId)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));

        QuizImport quizImport = quizImportRepository.findByIdAndQuizIdForUpdate(importId, quizId)
            .orElseThrow(() -> new ResourceNotFoundException("Quiz import record not found"));

        // Idempotent handling if the exact import was already confirmed
        if (quizImport.getStatus() == QuizImportStatus.IMPORTED) {
            return toSummaryResponse(quizImport);
        }

        if (quizImport.getStatus() != QuizImportStatus.VALIDATED || quizImport.getPreviewPayloadJson() == null) {
            throw new QuizConflictException(
                "Import cannot be confirmed because validation did not pass (status: " + quizImport.getStatus() + ")"
            );
        }

        if (quizAttemptRepository.countByQuizId(quizId) > 0) {
            throw new QuizConflictException(
                "Cannot import questions once participant attempts have already started"
            );
        }

        if (quizImportRepository.existsByQuizIdAndFileSha256AndStatus(
            quizId,
            quizImport.getFileSha256(),
            QuizImportStatus.IMPORTED
        )) {
            throw new QuizConflictException("An identical workbook has already been imported into this quiz");
        }

        List<PreviewRowDto> rows = deserializePreviewRows(quizImport.getPreviewPayloadJson());
        if (rows.isEmpty()) {
            throw new QuizConflictException("Import preview contains no valid questions");
        }

        int nextOrder = quizQuestionRepository.findMaxQuestionOrderByQuizId(quizId) + 1;
        List<QuizQuestion> questionsToSave = new ArrayList<>(rows.size());
        Set<String> hashesInBatch = new HashSet<>();

        for (PreviewRowDto row : rows) {
            if (!quiz.isNegativeMarkingEnabled() && row.negativeMarks().compareTo(BigDecimal.ZERO) > 0) {
                throw new QuizConflictException(
                    "Row " + row.rowNumber() + " sets negative marks while negative marking is disabled on the quiz"
                );
            }
            String questionHash = questionDomainService.computeQuestionHash(row.questionText());
            if (!hashesInBatch.add(questionHash)
                || quizQuestionRepository.existsByQuizIdAndQuestionHash(quizId, questionHash)) {
                throw new QuizConflictException(
                    "Duplicate question detected at row " + row.rowNumber() + "; transaction rolled back"
                );
            }

            QuizQuestion question = new QuizQuestion();
            question.setQuiz(quiz);
            question.setQuizImport(quizImport);
            question.setQuestionOrder(nextOrder++);
            question.setCategory(row.category());
            question.setQuestionType(QuestionType.SINGLE_CHOICE);
            question.setQuestionText(row.questionText());
            question.setQuestionHash(questionHash);
            question.setMarks(row.marks());
            question.setNegativeMarks(row.negativeMarks());
            question.setActive(true);

            Map<OptionLabel, String> optionTexts = Map.of(
                OptionLabel.A, row.optionA(),
                OptionLabel.B, row.optionB(),
                OptionLabel.C, row.optionC(),
                OptionLabel.D, row.optionD()
            );
            for (OptionLabel label : OptionLabel.values()) {
                QuizQuestionOption option = new QuizQuestionOption();
                option.setOptionLabel(label);
                option.setOptionOrder(label.getDefaultOrder());
                option.setOptionText(optionTexts.get(label));
                option.setCorrect(label == row.correctOption());
                question.addOption(option);
            }

            questionDomainService.validateSingleChoiceQuestion(question);
            questionsToSave.add(question);
        }

        quizQuestionRepository.saveAllAndFlush(questionsToSave);

        quizImport.setStatus(QuizImportStatus.IMPORTED);
        quizImport.setImportedCount(questionsToSave.size());
        quizImport.setConfirmedByAdmin(admin);
        quizImport.setConfirmedAt(OffsetDateTime.now(utcClock));
        QuizImport confirmed = quizImportRepository.saveAndFlush(quizImport);

        log.info(
            "Admin {} confirmed import {} for quiz {} ({} questions imported)",
            admin.getId(),
            confirmed.getId(),
            quizId,
            confirmed.getImportedCount()
        );
        return toSummaryResponse(confirmed);
    }

    @Transactional(readOnly = true)
    public List<QuizImportSummaryResponse> listImports(UUID quizId) {
        if (!quizRepository.existsById(quizId)) {
            throw new ResourceNotFoundException("Quiz not found");
        }
        return quizImportRepository.findByQuizIdOrderByCreatedAtDesc(quizId).stream()
            .map(this::toSummaryResponse)
            .toList();
    }

    private byte[] validateAndReadUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new QuizDomainException("Uploaded Excel file is required and must not be empty");
        }
        long maxBytes = quizProperties.getImportSettings().getMaxFileSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new QuizDomainException("Uploaded file exceeds maximum allowed size of " + maxBytes + " bytes");
        }

        String sanitized = sanitizeFilename(file.getOriginalFilename());
        if (!sanitized.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new QuizDomainException("Only .xlsx Excel workbooks are accepted");
        }

        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            String normalizedType = contentType.trim().toLowerCase(Locale.ROOT);
            if (!ALLOWED_CONTENT_TYPES.contains(normalizedType)) {
                throw new QuizDomainException("Unsupported Excel file content type: " + contentType);
            }
        }

        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0) {
                throw new QuizDomainException("Uploaded Excel file must not be empty");
            }
            if (bytes.length > maxBytes) {
                throw new QuizDomainException("Uploaded file exceeds maximum allowed size of " + maxBytes + " bytes");
            }
            if (!hasZipMagicBytes(bytes)) {
                throw new QuizDomainException("Uploaded file is not a valid .xlsx OOXML workbook");
            }
            return bytes;
        } catch (IOException ex) {
            throw new QuizDomainException("Unable to read uploaded Excel file");
        }
    }

    private ParseOutcome parseAndValidateWorkbook(byte[] bytes, Quiz quiz) {
        // Protect Apache POI against zip-bomb/decompression attacks
        ZipSecureFile.setMinInflateRatio(0.01d);
        ZipSecureFile.setMaxEntrySize(Math.max(quizProperties.getImportSettings().getMaxFileSizeBytes() * 4L, 10_485_760L));

        DataFormatter formatter = new DataFormatter(Locale.ROOT);
        List<ValidationErrorDto> errors = new ArrayList<>();
        List<PreviewRowDto> previewRows = new ArrayList<>();

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            if (workbook.getNumberOfSheets() == 0) {
                errors.add(new ValidationErrorDto(1, "workbook", "Workbook contains no worksheets"));
                return new ParseOutcome(0, 0, 0, errors, previewRows);
            }

            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                errors.add(new ValidationErrorDto(1, "header", "Header row is missing"));
                return new ParseOutcome(0, 0, 0, errors, previewRows);
            }

            List<String> actualHeaders = extractHeaderCells(headerRow, formatter);
            if (!headersMatch(actualHeaders)) {
                errors.add(new ValidationErrorDto(
                    1,
                    "header",
                    "Invalid headers. Expected exact columns: " + String.join(", ", TEMPLATE_HEADERS)
                ));
                return new ParseOutcome(0, 0, 0, errors, previewRows);
            }

            int lastNonBlankRowIdx = findLastNonBlankRowIndex(sheet, formatter);
            if (lastNonBlankRowIdx <= 0) {
                errors.add(new ValidationErrorDto(1, "rows", "Workbook contains no question rows"));
                return new ParseOutcome(0, 0, 0, errors, previewRows);
            }

            int totalDataRows = lastNonBlankRowIdx;
            int maxRows = quizProperties.getImportSettings().getMaxRows();
            if (totalDataRows > maxRows) {
                errors.add(new ValidationErrorDto(
                    1,
                    "rows",
                    "Workbook exceeds maximum allowed limit of " + maxRows + " question rows"
                ));
                return new ParseOutcome(totalDataRows, 0, totalDataRows, errors, previewRows);
            }

            Map<String, Integer> firstSeenQuestionRow = new HashMap<>();
            int validRows = 0;
            int invalidRows = 0;

            for (int rowIdx = 1; rowIdx <= lastNonBlankRowIdx; rowIdx++) {
                int excelRowNumber = rowIdx + 1;
                Row row = sheet.getRow(rowIdx);
                if (isRowCompletelyBlank(row, formatter)) {
                    invalidRows++;
                    errors.add(new ValidationErrorDto(
                        excelRowNumber,
                        "row",
                        "Blank row is not allowed between question rows"
                    ));
                    continue;
                }

                List<ValidationErrorDto> rowErrors = new ArrayList<>();
                PreviewRowDto parsed = validateSingleRow(
                    row,
                    excelRowNumber,
                    formatter,
                    quiz,
                    firstSeenQuestionRow,
                    rowErrors
                );
                if (rowErrors.isEmpty() && parsed != null) {
                    validRows++;
                    previewRows.add(parsed);
                } else {
                    invalidRows++;
                    errors.addAll(rowErrors);
                }
            }

            return new ParseOutcome(totalDataRows, validRows, invalidRows, errors, previewRows);
        } catch (Exception ex) {
            log.warn("Rejected malformed Excel workbook during preview parsing: {}", ex.getMessage());
            throw new QuizDomainException("Malformed or unreadable .xlsx workbook");
        }
    }

    private PreviewRowDto validateSingleRow(
        Row row,
        int excelRowNumber,
        DataFormatter formatter,
        Quiz quiz,
        Map<String, Integer> firstSeenQuestionRow,
        List<ValidationErrorDto> rowErrors
    ) {
        String questionText = readSafeCellString(row, 0, "Question", excelRowNumber, formatter, rowErrors);
        String optionA = readSafeCellString(row, 1, "Option A", excelRowNumber, formatter, rowErrors);
        String optionB = readSafeCellString(row, 2, "Option B", excelRowNumber, formatter, rowErrors);
        String optionC = readSafeCellString(row, 3, "Option C", excelRowNumber, formatter, rowErrors);
        String optionD = readSafeCellString(row, 4, "Option D", excelRowNumber, formatter, rowErrors);
        String correctRaw = readSafeCellString(row, 5, "Correct Option", excelRowNumber, formatter, rowErrors);
        String marksRaw = readSafeCellString(row, 6, "Marks", excelRowNumber, formatter, rowErrors);
        String negMarksRaw = readSafeCellString(row, 7, "Negative Marks", excelRowNumber, formatter, rowErrors);
        String category = readSafeCellString(row, 8, "Category", excelRowNumber, formatter, rowErrors);

        if (questionText.isBlank()) {
            rowErrors.add(new ValidationErrorDto(excelRowNumber, "Question", "Question text is required"));
        } else {
            String hash = questionDomainService.computeQuestionHash(questionText);
            Integer previousRow = firstSeenQuestionRow.putIfAbsent(hash, excelRowNumber);
            if (previousRow != null) {
                rowErrors.add(new ValidationErrorDto(
                    excelRowNumber,
                    "Question",
                    "Duplicate question matches row " + previousRow + " in the same workbook"
                ));
            } else if (quizQuestionRepository.existsByQuizIdAndQuestionHash(quiz.getId(), hash)) {
                rowErrors.add(new ValidationErrorDto(
                    excelRowNumber,
                    "Question",
                    "Question already exists in this quiz"
                ));
            }
        }

        List<String> optionTexts = List.of(optionA, optionB, optionC, optionD);
        List<String> optionFields = List.of("Option A", "Option B", "Option C", "Option D");
        Set<String> distinctOptions = new HashSet<>();
        for (int i = 0; i < optionTexts.size(); i++) {
            String opt = optionTexts.get(i);
            String field = optionFields.get(i);
            if (opt.isBlank()) {
                rowErrors.add(new ValidationErrorDto(excelRowNumber, field, field + " is required"));
            } else {
                String normalized = opt.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
                if (!distinctOptions.add(normalized)) {
                    rowErrors.add(new ValidationErrorDto(
                        excelRowNumber,
                        field,
                        "All four options (A, B, C, D) must be distinct"
                    ));
                }
            }
        }

        OptionLabel correctOption = null;
        if (correctRaw.isBlank()) {
            rowErrors.add(new ValidationErrorDto(excelRowNumber, "Correct Option", "Correct Option is required"));
        } else {
            try {
                correctOption = OptionLabel.valueOf(correctRaw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                rowErrors.add(new ValidationErrorDto(
                    excelRowNumber,
                    "Correct Option",
                    "Correct Option must be A, B, C, or D"
                ));
            }
        }

        BigDecimal marks = parseDecimal(marksRaw, "Marks", excelRowNumber, rowErrors);
        if (marks != null && marks.compareTo(BigDecimal.ZERO) <= 0) {
            rowErrors.add(new ValidationErrorDto(excelRowNumber, "Marks", "Marks must be greater than zero"));
        } else if (marksRaw.isBlank()) {
            rowErrors.add(new ValidationErrorDto(excelRowNumber, "Marks", "Marks is required"));
        }

        BigDecimal negativeMarks = BigDecimal.ZERO;
        if (!negMarksRaw.isBlank()) {
            BigDecimal parsedNeg = parseDecimal(negMarksRaw, "Negative Marks", excelRowNumber, rowErrors);
            if (parsedNeg != null) {
                if (parsedNeg.compareTo(BigDecimal.ZERO) < 0) {
                    rowErrors.add(new ValidationErrorDto(
                        excelRowNumber,
                        "Negative Marks",
                        "Negative Marks cannot be negative"
                    ));
                } else if (!quiz.isNegativeMarkingEnabled() && parsedNeg.compareTo(BigDecimal.ZERO) > 0) {
                    rowErrors.add(new ValidationErrorDto(
                        excelRowNumber,
                        "Negative Marks",
                        "Negative Marks must be 0 when negative marking is disabled on this quiz"
                    ));
                } else {
                    negativeMarks = parsedNeg;
                }
            }
        }

        String normalizedCategory = category.isBlank() ? null : category;
        if (normalizedCategory != null && normalizedCategory.length() > 100) {
            rowErrors.add(new ValidationErrorDto(
                excelRowNumber,
                "Category",
                "Category must not exceed 100 characters"
            ));
        }

        if (!rowErrors.isEmpty()) {
            return null;
        }
        return new PreviewRowDto(
            excelRowNumber,
            questionText,
            optionA,
            optionB,
            optionC,
            optionD,
            correctOption,
            marks,
            negativeMarks,
            normalizedCategory
        );
    }

    private BigDecimal parseDecimal(
        String raw,
        String field,
        int excelRowNumber,
        List<ValidationErrorDto> rowErrors
    ) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            rowErrors.add(new ValidationErrorDto(excelRowNumber, field, field + " must be a valid decimal number"));
            return null;
        }
    }

    private String readSafeCellString(
        Row row,
        int columnIndex,
        String field,
        int excelRowNumber,
        DataFormatter formatter,
        List<ValidationErrorDto> rowErrors
    ) {
        if (row == null) {
            return "";
        }
        Cell cell = row.getCell(columnIndex, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.FORMULA || cell.getCellType() == CellType.ERROR) {
            rowErrors.add(new ValidationErrorDto(
                excelRowNumber,
                field,
                field + " contains an unsupported formula or error cell"
            ));
            return "";
        }
        return formatter.formatCellValue(cell).trim();
    }

    private List<String> extractHeaderCells(Row headerRow, DataFormatter formatter) {
        int lastCellNum = Math.max(headerRow.getLastCellNum(), (short) TEMPLATE_HEADERS.size());
        List<String> headers = new ArrayList<>();
        for (int col = 0; col < lastCellNum; col++) {
            Cell cell = headerRow.getCell(col, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            String value = cell == null ? "" : formatter.formatCellValue(cell).trim();
            if (col < TEMPLATE_HEADERS.size() || !value.isEmpty()) {
                headers.add(value);
            }
        }
        return headers;
    }

    private boolean headersMatch(List<String> actualHeaders) {
        if (actualHeaders.size() != TEMPLATE_HEADERS.size()) {
            return false;
        }
        for (int i = 0; i < TEMPLATE_HEADERS.size(); i++) {
            if (!TEMPLATE_HEADERS.get(i).equalsIgnoreCase(actualHeaders.get(i))) {
                return false;
            }
        }
        return true;
    }

    private int findLastNonBlankRowIndex(Sheet sheet, DataFormatter formatter) {
        for (int rowIdx = sheet.getLastRowNum(); rowIdx >= 1; rowIdx--) {
            if (!isRowCompletelyBlank(sheet.getRow(rowIdx), formatter)) {
                return rowIdx;
            }
        }
        return 0;
    }

    private boolean isRowCompletelyBlank(Row row, DataFormatter formatter) {
        if (row == null) {
            return true;
        }
        for (int col = 0; col < TEMPLATE_HEADERS.size(); col++) {
            Cell cell = row.getCell(col, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            if (cell != null && !formatter.formatCellValue(cell).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private boolean hasZipMagicBytes(byte[] bytes) {
        if (bytes.length < ZIP_MAGIC_BYTES.length) {
            return false;
        }
        for (int i = 0; i < ZIP_MAGIC_BYTES.length; i++) {
            if (bytes[i] != ZIP_MAGIC_BYTES[i]) {
                return false;
            }
        }
        return true;
    }

    private String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new QuizDomainException("Uploaded Excel filename is required");
        }
        String baseName = Paths.get(originalFilename.replace('\\', '/')).getFileName().toString().trim();
        if (baseName.isEmpty() || baseName.length() > 255) {
            throw new QuizDomainException("Invalid uploaded Excel filename");
        }
        return baseName;
    }

    private String resolveSafeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return XLSX_CONTENT_TYPE;
        }
        String trimmed = contentType.trim();
        return trimmed.length() > 120 ? trimmed.substring(0, 120) : trimmed;
    }

    private String computeSha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HEX.formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String serializeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize import payload", ex);
        }
    }

    private List<PreviewRowDto> deserializePreviewRows(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize validated import rows", ex);
        }
    }

    private List<ValidationErrorDto> deserializeValidationErrors(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private Admin resolveAdmin(AuthenticatedUser user) {
        if (user == null || user.id() == null || !"ADMIN".equals(user.accountType())) {
            throw new InvalidCredentialsException("Admin authentication required");
        }
        return adminRepository.findById(user.id())
            .filter(Admin::isActive)
            .orElseThrow(() -> new InvalidCredentialsException("Authenticated admin account is unavailable"));
    }

    private QuizImportSummaryResponse toSummaryResponse(QuizImport quizImport) {
        return new QuizImportSummaryResponse(
            quizImport.getId(),
            quizImport.getQuiz().getId(),
            quizImport.getOriginalFilename(),
            quizImport.getFileSizeBytes(),
            quizImport.getFileSha256(),
            quizImport.getStatus(),
            quizImport.getTotalRows(),
            quizImport.getValidRows(),
            quizImport.getInvalidRows(),
            quizImport.getImportedCount(),
            quizImport.getUploadedByAdmin().getUsername(),
            quizImport.getConfirmedByAdmin() != null ? quizImport.getConfirmedByAdmin().getUsername() : null,
            quizImport.getConfirmedAt(),
            quizImport.getCreatedAt(),
            deserializeValidationErrors(quizImport.getValidationErrorsJson())
        );
    }

    private record ParseOutcome(
        int totalRows,
        int validRows,
        int invalidRows,
        List<ValidationErrorDto> errors,
        List<PreviewRowDto> previewRows
    ) {
    }
}
