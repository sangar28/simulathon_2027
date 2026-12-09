import React, { useRef, useState } from 'react';
import {
  CheckCircle2,
  Download,
  FileSpreadsheet,
  History,
  RefreshCw,
  Upload,
} from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppModal,
  AppSectionHeader,
  AppSpecTable,
} from '../ui';
import type { AppBadgeTone } from '../ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import {
  confirmQuizExcelImport,
  downloadQuizTemplate,
  previewQuizExcelImport,
} from '../../services/adminQuizService';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminQuiz,
  QuizImportPreviewResponse,
  QuizImportStatus,
  QuizImportSummaryResponse,
} from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

export interface QuizExcelImportPanelProps {
  quiz: AdminQuiz;
  imports: QuizImportSummaryResponse[];
  isLoadingImports: boolean;
  importsError: string | null;
  onRetryImports: () => void;
  onImportConfirmed: () => Promise<void> | void;
}

const IMPORT_STATUS_TONE: Record<QuizImportStatus, AppBadgeTone> = {
  UPLOADED: 'neutral',
  VALIDATED: 'gold',
  VALIDATION_FAILED: 'danger',
  IMPORTED: 'success',
  CANCELLED: 'neutral',
  FAILED: 'danger',
};

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export const QuizExcelImportPanel: React.FC<QuizExcelImportPanelProps> = ({
  quiz,
  imports,
  isLoadingImports,
  importsError,
  onRetryImports,
  onImportConfirmed,
}) => {
  const { accessToken } = useAdminAuth();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [isDownloadingTemplate, setIsDownloadingTemplate] = useState(false);
  const [templateError, setTemplateError] = useState<string | null>(null);
  const [templateSuccess, setTemplateSuccess] = useState<string | null>(null);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<string | null>(null);
  const [isPreviewing, setIsPreviewing] = useState(false);
  const [previewError, setPreviewError] = useState<string | null>(null);
  const [previewResult, setPreviewResult] = useState<QuizImportPreviewResponse | null>(null);

  const [confirmModalOpen, setConfirmModalOpen] = useState(false);
  const [isConfirming, setIsConfirming] = useState(false);
  const [confirmError, setConfirmError] = useState<string | null>(null);
  const [confirmSuccess, setConfirmSuccess] = useState<string | null>(null);
  const [confirmedImportIds, setConfirmedImportIds] = useState<Set<string>>(() => new Set());

  const [expandedHistoryId, setExpandedHistoryId] = useState<string | null>(null);

  const attemptsExist = quiz.attemptCount > 0;

  const handleDownloadTemplate = async () => {
    if (isDownloadingTemplate) return;
    if (!accessToken) {
      setTemplateError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    setIsDownloadingTemplate(true);
    setTemplateError(null);
    setTemplateSuccess(null);

    try {
      const result = await downloadQuizTemplate(accessToken);
      const filename = result.filename || 'thiran-2027-quiz-question-template.xlsx';
      const objectUrl = window.URL.createObjectURL(result.blob);
      const link = document.createElement('a');
      link.href = objectUrl;
      link.download = filename;
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(objectUrl);
      setTemplateSuccess(`Downloaded template "${filename}".`);
    } catch (err) {
      setTemplateError(
        err instanceof ApiClientError
          ? err.message
          : 'Failed to download the Excel template. Please try again.'
      );
    } finally {
      setIsDownloadingTemplate(false);
    }
  };

  const handleFileChange = (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0] ?? null;
    setFileError(null);
    setPreviewError(null);
    setConfirmError(null);
    setConfirmSuccess(null);
    setPreviewResult(null);

    if (!file) {
      setSelectedFile(null);
      return;
    }

    if (!file.name.toLowerCase().endsWith('.xlsx')) {
      setSelectedFile(null);
      setFileError('Only `.xlsx` Excel workbooks are accepted.');
      return;
    }

    setSelectedFile(file);
  };

  const handlePreviewUpload = async () => {
    if (!selectedFile || isPreviewing) return;
    if (!accessToken) {
      setPreviewError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    setIsPreviewing(true);
    setPreviewError(null);
    setConfirmError(null);
    setConfirmSuccess(null);

    try {
      const preview = await previewQuizExcelImport(quiz.id, selectedFile, accessToken);
      setPreviewResult(preview);
      onRetryImports();
    } catch (err) {
      setPreviewError(
        err instanceof ApiClientError
          ? err.message
          : 'Unable to validate the uploaded Excel file. Please verify the file and retry.'
      );
    } finally {
      setIsPreviewing(false);
    }
  };

  const isPreviewAlreadyConfirmed =
    previewResult !== null &&
    (previewResult.status === 'IMPORTED' || confirmedImportIds.has(previewResult.importId));

  const canConfirmImport =
    previewResult !== null &&
    previewResult.readyToConfirm &&
    previewResult.status === 'VALIDATED' &&
    !isPreviewAlreadyConfirmed &&
    !attemptsExist;

  const handleConfirmImport = async () => {
    if (!previewResult || !canConfirmImport || isConfirming) return;
    if (!accessToken) {
      setConfirmError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    setIsConfirming(true);
    setConfirmError(null);

    try {
      const summary = await confirmQuizExcelImport(quiz.id, previewResult.importId, accessToken);
      setConfirmedImportIds((prev) => {
        const next = new Set(prev);
        next.add(previewResult.importId);
        return next;
      });
      setPreviewResult((prev) => (prev ? { ...prev, status: summary.status, readyToConfirm: false } : prev));
      setConfirmModalOpen(false);
      setSelectedFile(null);
      if (fileInputRef.current) {
        fileInputRef.current.value = '';
      }
      setConfirmSuccess(
        `Imported ${summary.importedCount} validated question(s) from "${summary.originalFilename}".`
      );
      await onImportConfirmed();
    } catch (err) {
      setConfirmError(
        err instanceof ApiClientError
          ? err.message
          : 'Failed to confirm question import. No partial questions were imported.'
      );
    } finally {
      setIsConfirming(false);
    }
  };

  return (
    <div className="portal-stack">
      {attemptsExist && (
        <AppAlert tone="warning" title="Quiz Has Active Attempts">
          {quiz.attemptCount} participant attempt(s) already exist. New question imports cannot be
          confirmed into this quiz, though template download and import history remain available.
        </AppAlert>
      )}

      {/* Step 1: Download Template */}
      <AppCard
        variant="surface"
        accent="blue"
        padding="md"
        header={
          <AppSectionHeader
            eyebrow="STEP 1 · OFFICIAL TEMPLATE"
            title="Download Excel Question Template"
            subtitle="Use the official `.xlsx` workbook structure (Question, Option A–D, Correct Option, Marks, Negative Marks, Category)."
            headingAs="h3"
            actions={
              <AppButton
                variant="secondary"
                size="sm"
                loading={isDownloadingTemplate}
                disabled={isDownloadingTemplate}
                leftIcon={<Download size={14} />}
                onClick={() => void handleDownloadTemplate()}
              >
                {isDownloadingTemplate ? 'Downloading...' : 'Download Template (.xlsx)'}
              </AppButton>
            }
          />
        }
      >
        {templateSuccess && (
          <AppAlert tone="success" onDismiss={() => setTemplateSuccess(null)}>
            {templateSuccess}
          </AppAlert>
        )}
        {templateError && (
          <AppAlert tone="danger" onDismiss={() => setTemplateError(null)}>
            {templateError}
          </AppAlert>
        )}
        {!templateSuccess && !templateError && (
          <p style={{ margin: 0, fontSize: '0.88rem', color: 'var(--ink-secondary)' }}>
            All imports require four distinct options (A–D), a valid Correct Option (`A`, `B`, `C`,
            or `D`), positive Marks, and zero or positive Negative Marks.
          </p>
        )}
      </AppCard>

      {/* Step 2: Upload & Preview */}
      <AppCard
        variant="surface"
        accent="amber"
        padding="md"
        header={
          <AppSectionHeader
            eyebrow="STEP 2 · VALIDATION PREVIEW"
            title="Upload Workbook & Validate"
            subtitle="Preview checks workbook headers, row formats, and duplicate questions without inserting questions into the quiz."
            headingAs="h3"
          />
        }
      >
        <div className="ds-form">
          <div className="admin-file-picker">
            <div className="admin-file-meta">
              <strong style={{ fontSize: '0.92rem', color: 'var(--ink-primary)' }}>
                {selectedFile ? selectedFile.name : 'Select an .xlsx question workbook'}
              </strong>
              <span style={{ fontSize: '0.82rem', color: 'var(--ink-secondary)' }}>
                {selectedFile
                  ? `Size: ${formatFileSize(selectedFile.size)} · Ready to upload for preview`
                  : 'Accepted format: .xlsx only'}
              </span>
            </div>

            <div className="admin-action-row">
              <input
                ref={fileInputRef}
                type="file"
                accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                onChange={handleFileChange}
                style={{ display: 'none' }}
                aria-label="Choose .xlsx file"
              />
              <AppButton
                variant="secondary"
                size="sm"
                leftIcon={<FileSpreadsheet size={14} />}
                disabled={isPreviewing || isConfirming}
                onClick={() => fileInputRef.current?.click()}
              >
                {selectedFile ? 'Change File' : 'Choose .xlsx File'}
              </AppButton>

              <AppButton
                variant="primary"
                size="sm"
                loading={isPreviewing}
                disabled={!selectedFile || isPreviewing || isConfirming}
                leftIcon={<Upload size={14} />}
                onClick={() => void handlePreviewUpload()}
              >
                {isPreviewing ? 'Validating Workbook...' : 'Upload & Preview'}
              </AppButton>
            </div>
          </div>

          {fileError && (
            <AppAlert tone="danger" onDismiss={() => setFileError(null)}>
              {fileError}
            </AppAlert>
          )}

          {previewError && (
            <AppAlert tone="danger" title="Preview Failed" onDismiss={() => setPreviewError(null)}>
              {previewError}
            </AppAlert>
          )}

          {confirmSuccess && (
            <AppAlert
              tone="success"
              title="Import Confirmed"
              onDismiss={() => setConfirmSuccess(null)}
            >
              {confirmSuccess}
            </AppAlert>
          )}

          {previewResult && (
            <div className="portal-stack" style={{ gap: '18px', marginTop: '6px' }}>
              <AppCard variant="panel" accent={previewResult.readyToConfirm ? 'blue' : 'magenta'} padding="md">
                <div className="admin-phase-header" style={{ marginBottom: '14px' }}>
                  <div>
                    <div className="admin-phase-badges">
                      <AppBadge tone={IMPORT_STATUS_TONE[previewResult.status]} dot>
                        {previewResult.status}
                      </AppBadge>
                      <AppBadge tone="success">{previewResult.validRows} VALID</AppBadge>
                      <AppBadge tone={previewResult.invalidRows > 0 ? 'danger' : 'neutral'}>
                        {previewResult.invalidRows} INVALID
                      </AppBadge>
                    </div>
                    <strong style={{ fontSize: '1rem', color: 'var(--ink-primary)' }}>
                      {previewResult.originalFilename}
                    </strong>
                  </div>

                  {!isPreviewAlreadyConfirmed && (
                    <AppButton
                      variant="primary"
                      size="sm"
                      disabled={!canConfirmImport || isConfirming}
                      leftIcon={<CheckCircle2 size={14} />}
                      onClick={() => {
                        setConfirmError(null);
                        setConfirmModalOpen(true);
                      }}
                    >
                      Confirm Import ({previewResult.validRows} Questions)
                    </AppButton>
                  )}
                </div>

                <AppSpecTable
                  rows={[
                    { label: 'Total Rows Parsed', value: String(previewResult.totalRows), mono: true },
                    {
                      label: 'Valid / Invalid Rows',
                      value: `${previewResult.validRows} valid · ${previewResult.invalidRows} invalid`,
                      mono: true,
                    },
                    { label: 'File Size', value: formatFileSize(previewResult.fileSizeBytes), mono: true },
                    { label: 'SHA-256 Digest', value: previewResult.fileSha256, mono: true },
                    {
                      label: 'Ready to Confirm',
                      value: isPreviewAlreadyConfirmed
                        ? 'Already Confirmed'
                        : previewResult.readyToConfirm
                          ? 'Yes — All checks passed'
                          : 'No — Fix validation errors and re-upload',
                    },
                  ]}
                />
              </AppCard>

              {previewResult.errors.length > 0 && (
                <AppCard
                  variant="panel"
                  accent="magenta"
                  padding="md"
                  header={
                    <AppSectionHeader
                      eyebrow="ROW-LEVEL ERRORS"
                      title={`Validation Errors (${previewResult.errors.length})`}
                      subtitle="Fix these errors in your workbook and upload again before confirming."
                      headingAs="h3"
                    />
                  }
                >
                  <div className="ds-table-wrap">
                    <table className="ds-table">
                      <thead>
                        <tr>
                          <th>Row</th>
                          <th>Field</th>
                          <th>Error Message</th>
                        </tr>
                      </thead>
                      <tbody>
                        {previewResult.errors.map((err, idx) => (
                          <tr key={`${err.rowNumber}-${err.field}-${idx}`}>
                            <td className="mono">{err.rowNumber}</td>
                            <td className="mono">{err.field}</td>
                            <td style={{ color: 'var(--ds-danger-ink)' }}>{err.message}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </AppCard>
              )}

              {previewResult.previewRows.length > 0 && (
                <AppCard
                  variant="panel"
                  accent="blue"
                  padding="md"
                  header={
                    <AppSectionHeader
                      eyebrow="WORKBOOK PREVIEW"
                      title={`Validated Rows Preview (${previewResult.previewRows.length})`}
                      subtitle="Review the parsed questions and answer keys below prior to transactional confirmation."
                      headingAs="h3"
                    />
                  }
                >
                  <div className="ds-table-wrap">
                    <table className="ds-table">
                      <thead>
                        <tr>
                          <th>Row</th>
                          <th>Question</th>
                          <th>Option A</th>
                          <th>Option B</th>
                          <th>Option C</th>
                          <th>Option D</th>
                          <th>Correct</th>
                          <th>Marks</th>
                          <th>Neg</th>
                          <th>Category</th>
                        </tr>
                      </thead>
                      <tbody>
                        {previewResult.previewRows.map((row) => (
                          <tr key={row.rowNumber}>
                            <td className="mono">{row.rowNumber}</td>
                            <td style={{ minWidth: '220px' }}>{row.questionText}</td>
                            <td>{row.optionA}</td>
                            <td>{row.optionB}</td>
                            <td>{row.optionC}</td>
                            <td>{row.optionD}</td>
                            <td>
                              <AppBadge tone="success">{row.correctOption}</AppBadge>
                            </td>
                            <td className="mono">{row.marks}</td>
                            <td className="mono">{row.negativeMarks}</td>
                            <td>{row.category ?? '—'}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </AppCard>
              )}
            </div>
          )}
        </div>
      </AppCard>

      {/* Step 3: Import Audit History */}
      <AppCard
        variant="surface"
        accent="blue"
        padding="md"
        header={
          <AppSectionHeader
            eyebrow="AUDIT LOG"
            title="Import History"
            subtitle="Chronological history of uploaded workbooks, validation outcomes, and confirmed imports."
            headingAs="h3"
            actions={
              <AppButton
                variant="secondary"
                size="sm"
                loading={isLoadingImports}
                leftIcon={<RefreshCw size={14} />}
                onClick={onRetryImports}
              >
                Refresh History
              </AppButton>
            }
          />
        }
      >
        {isLoadingImports ? (
          <div
            role="status"
            aria-live="polite"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '10px',
              color: 'var(--ink-secondary)',
              fontSize: '0.92rem',
            }}
          >
            <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
            <span>Loading import history...</span>
          </div>
        ) : importsError ? (
          <AppAlert tone="danger" title="Failed to load import history">
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '12px',
                flexWrap: 'wrap',
              }}
            >
              <span>{importsError}</span>
              <AppButton variant="secondary" size="sm" onClick={onRetryImports}>
                Retry
              </AppButton>
            </div>
          </AppAlert>
        ) : imports.length === 0 ? (
          <div className="admin-empty-state" role="status">
            <div className="admin-empty-icon" aria-hidden="true">
              <History size={20} />
            </div>
            <h4 className="admin-empty-title">No import history yet</h4>
            <p className="admin-empty-copy">
              Workbook uploads and confirmed question imports for this quiz will appear here.
            </p>
          </div>
        ) : (
          <div className="ds-table-wrap">
            <table className="ds-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Filename</th>
                  <th>Status</th>
                  <th>Rows (Valid / Invalid)</th>
                  <th>Imported</th>
                  <th>Admins</th>
                  <th>Errors</th>
                </tr>
              </thead>
              <tbody>
                {imports.map((entry) => {
                  const isExpanded = expandedHistoryId === entry.id;
                  return (
                    <React.Fragment key={entry.id}>
                      <tr>
                        <td className="mono">{formatDateTimeDisplay(entry.createdAt)}</td>
                        <td>
                          <div style={{ fontWeight: 600 }}>{entry.originalFilename}</div>
                          <div className="mono" style={{ fontSize: '0.74rem', color: 'var(--ink-muted)' }}>
                            {formatFileSize(entry.fileSizeBytes)}
                          </div>
                        </td>
                        <td>
                          <AppBadge tone={IMPORT_STATUS_TONE[entry.status]} dot>
                            {entry.status}
                          </AppBadge>
                        </td>
                        <td className="mono">
                          {entry.totalRows} total ({entry.validRows} / {entry.invalidRows})
                        </td>
                        <td className="mono">{entry.importedCount}</td>
                        <td>
                          <div style={{ fontSize: '0.82rem' }}>
                            Uploaded: <span className="mono">{entry.uploadedByUsername}</span>
                          </div>
                          {entry.confirmedByUsername && (
                            <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                              Confirmed: <span className="mono">{entry.confirmedByUsername}</span>
                            </div>
                          )}
                        </td>
                        <td>
                          {entry.errors.length === 0 ? (
                            <span style={{ color: 'var(--ink-muted)' }}>None</span>
                          ) : (
                            <AppButton
                              variant="ghost"
                              size="sm"
                              onClick={() =>
                                setExpandedHistoryId(isExpanded ? null : entry.id)
                              }
                            >
                              {isExpanded
                                ? `Hide (${entry.errors.length})`
                                : `View (${entry.errors.length})`}
                            </AppButton>
                          )}
                        </td>
                      </tr>
                      {isExpanded && entry.errors.length > 0 && (
                        <tr>
                          <td colSpan={7} style={{ background: 'var(--bg-soft)' }}>
                            <div style={{ display: 'grid', gap: '6px' }}>
                              {entry.errors.map((err, idx) => (
                                <div key={idx} style={{ fontSize: '0.82rem', color: 'var(--ds-danger-ink)' }}>
                                  <span className="mono">
                                    Row {err.rowNumber} ({err.field}):
                                  </span>{' '}
                                  {err.message}
                                </div>
                              ))}
                            </div>
                          </td>
                        </tr>
                      )}
                    </React.Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </AppCard>

      <AppModal
        open={confirmModalOpen}
        onClose={() => {
          if (!isConfirming) {
            setConfirmModalOpen(false);
            setConfirmError(null);
          }
        }}
        closeOnBackdrop={!isConfirming}
        eyebrow="STEP 3 · TRANSACTIONAL CONFIRMATION"
        title="Confirm Question Import"
        footer={
          <>
            <AppButton
              variant="secondary"
              disabled={isConfirming}
              onClick={() => {
                setConfirmModalOpen(false);
                setConfirmError(null);
              }}
            >
              Cancel
            </AppButton>
            <AppButton
              variant="primary"
              loading={isConfirming}
              disabled={isConfirming || !canConfirmImport}
              leftIcon={<CheckCircle2 size={14} />}
              onClick={() => void handleConfirmImport()}
            >
              {isConfirming ? 'Importing Questions...' : 'Confirm & Import'}
            </AppButton>
          </>
        }
      >
        <div className="ds-form">
          {confirmError && (
            <AppAlert tone="danger" title="Confirmation Failed">
              {confirmError}
            </AppAlert>
          )}
          <p style={{ margin: 0, fontSize: '0.92rem', color: 'var(--ink-secondary)', lineHeight: 1.6 }}>
            Are you sure you want to import{' '}
            <strong>{previewResult?.validRows ?? 0} validated question(s)</strong> from{' '}
            <strong>{previewResult?.originalFilename}</strong> into{' '}
            <strong>{quiz.title}</strong>? All questions and options will be inserted in a single
            atomic transaction.
          </p>
        </div>
      </AppModal>
    </div>
  );
};

export default QuizExcelImportPanel;
