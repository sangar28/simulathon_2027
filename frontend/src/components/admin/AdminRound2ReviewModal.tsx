import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Archive,
  Award,
  CheckCircle2,
  ClipboardCheck,
  Download,
  ExternalLink,
  Eye,
  FileText,
  History,
  Save,
  Send,
  Users,
  XCircle,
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
import { ApiClientError } from '../../services/apiClient';
import {
  downloadAdminRound2File,
  downloadAdminRound2TeamZip,
  getAdminRound2TeamDetail,
  saveAdminRound2Evaluation,
  shortlistRound2TeamForRound3,
} from '../../services/round2AdminService';
import type { ManualShortlistDecision } from '../../types/admin';
import type { AdminRound2File, AdminRound2TeamDetail } from '../../types/round2';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';
import {
  computeWeightedEvaluationScore,
  formatBytesDisplay,
} from '../../utils/round2Validation';

export interface AdminRound2ReviewModalProps {
  open: boolean;
  teamId: string | null;
  onClose: () => void;
  onUpdated: () => void;
}

const SUBMISSION_TONE: Record<string, AppBadgeTone> = {
  DRAFT: 'gold',
  SUBMITTED: 'blue',
  UNDER_REVIEW: 'magenta',
  EVALUATED: 'success',
};

function triggerBlobDownload(blob: Blob, filename: string) {
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = objectUrl;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1500);
}

export const AdminRound2ReviewModal: React.FC<AdminRound2ReviewModalProps> = ({
  open,
  teamId,
  onClose,
  onUpdated,
}) => {
  const { accessToken } = useAdminAuth();

  const [detail, setDetail] = useState<AdminRound2TeamDetail | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [scoresByItemId, setScoresByItemId] = useState<Record<string, number>>({});
  const [commentsByItemId, setCommentsByItemId] = useState<Record<string, string>>({});
  const [evalRemarks, setEvalRemarks] = useState('');
  const [isSavingEval, setIsSavingEval] = useState(false);
  const [evalError, setEvalError] = useState<string | null>(null);
  const [evalSuccess, setEvalSuccess] = useState<string | null>(null);

  const [selectedDecision, setSelectedDecision] = useState<ManualShortlistDecision>('SHORTLISTED');
  const [shortlistRemarks, setShortlistRemarks] = useState('');
  const [pendingConfirm, setPendingConfirm] = useState(false);
  const [isSubmittingShortlist, setIsSubmittingShortlist] = useState(false);
  const [shortlistError, setShortlistError] = useState<string | null>(null);
  const [shortlistSuccess, setShortlistSuccess] = useState<string | null>(null);

  const [busyFileId, setBusyFileId] = useState<string | null>(null);
  const [isDownloadingZip, setIsDownloadingZip] = useState(false);
  const [previewState, setPreviewState] = useState<{
    filename: string;
    contentType: string;
    url: string;
  } | null>(null);

  const hydrateFormFromDetail = useCallback((data: AdminRound2TeamDetail) => {
    const initialScores: Record<string, number> = {};
    const initialComments: Record<string, string> = {};

    const sourceEval =
      data.currentDraftEvaluation ??
      data.evaluationHistory.find((e) => e.evaluationStatus === 'FINALIZED') ??
      null;

    for (const item of data.activeCriteria.items) {
      const matched = sourceEval?.criterionScores.find(
        (s) => s.criterionItemId === item.id || s.criterionName === item.name
      );
      initialScores[item.id] = matched ? matched.awardedScore : 0;
      initialComments[item.id] = matched?.comment ?? '';
    }

    setScoresByItemId(initialScores);
    setCommentsByItemId(initialComments);
    setEvalRemarks(sourceEval?.remarks ?? data.evaluationRemarks ?? '');
    setSelectedDecision(data.shortlistedForRound3 ? 'REJECTED' : 'SHORTLISTED');
    setShortlistRemarks('');
    setPendingConfirm(false);
  }, []);

  const loadDetail = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken || !teamId) return;
      setIsLoading(true);
      setLoadError(null);
      setEvalError(null);
      setEvalSuccess(null);
      setShortlistError(null);
      setShortlistSuccess(null);

      try {
        const res = await getAdminRound2TeamDetail(teamId, accessToken, signal);
        setDetail(res);
        hydrateFormFromDetail(res);
      } catch (err) {
        if (signal?.aborted) return;
        setLoadError(
          err instanceof ApiClientError ? err.message : 'Unable to load Round 2 submission detail.'
        );
      } finally {
        if (!signal?.aborted) setIsLoading(false);
      }
    },
    [accessToken, teamId, hydrateFormFromDetail]
  );

  useEffect(() => {
    if (!open || !teamId) return;
    const controller = new AbortController();
    void loadDetail(controller.signal);
    return () => controller.abort();
  }, [open, teamId, loadDetail]);

  useEffect(() => {
    return () => {
      if (previewState?.url) URL.revokeObjectURL(previewState.url);
    };
  }, [previewState]);

  const liveWeightedTotal = useMemo(() => {
    if (!detail) return 0;
    return computeWeightedEvaluationScore(detail.activeCriteria.items, scoresByItemId);
  }, [detail, scoresByItemId]);

  const handleSaveEvaluation = async (finalizeEvaluation: boolean) => {
    if (!accessToken || !detail) return;
    setIsSavingEval(true);
    setEvalError(null);
    setEvalSuccess(null);

    try {
      await saveAdminRound2Evaluation(
        detail.teamId,
        {
          criteriaVersionId: detail.activeCriteria.id,
          scores: detail.activeCriteria.items.map((item) => ({
            criterionItemId: item.id,
            awardedScore: Number.isFinite(scoresByItemId[item.id]) ? scoresByItemId[item.id] : 0,
            comment: commentsByItemId[item.id]?.trim() || null,
          })),
          remarks: evalRemarks.trim() || null,
          finalizeEvaluation,
        },
        accessToken
      );

      setEvalSuccess(
        finalizeEvaluation
          ? 'Final evaluation recorded and score saved.'
          : 'Draft evaluation saved.'
      );
      await loadDetail();
      onUpdated();
    } catch (err) {
      setEvalError(
        err instanceof ApiClientError ? err.message : 'Failed to save team evaluation.'
      );
    } finally {
      setIsSavingEval(false);
    }
  };

  const handleConfirmShortlist = async () => {
    if (!accessToken || !detail) return;
    setIsSubmittingShortlist(true);
    setShortlistError(null);
    setShortlistSuccess(null);

    try {
      const response = await shortlistRound2TeamForRound3(
        detail.teamId,
        {
          decision: selectedDecision,
          remarks: shortlistRemarks.trim() || null,
        },
        accessToken
      );
      setShortlistSuccess(
        `Decision recorded: ${response.decision} (Round 3 status: ${response.targetPhaseStatus.eligibilityStatus}).`
      );
      setPendingConfirm(false);
      await loadDetail();
      onUpdated();
    } catch (err) {
      setShortlistError(
        err instanceof ApiClientError ? err.message : 'Unable to record Round 3 shortlist decision.'
      );
    } finally {
      setIsSubmittingShortlist(false);
    }
  };

  const handleOpenFile = async (file: AdminRound2File, inline: boolean) => {
    if (!accessToken || !detail) return;
    setBusyFileId(file.id);
    setLoadError(null);
    try {
      const res = await downloadAdminRound2File(detail.teamId, file.id, inline, accessToken);
      if (inline && file.previewable) {
        if (previewState?.url) URL.revokeObjectURL(previewState.url);
        setPreviewState({
          filename: res.filename || file.sanitizedFilename,
          contentType: res.contentType || file.detectedMimeType || 'application/octet-stream',
          url: URL.createObjectURL(res.blob),
        });
      } else {
        triggerBlobDownload(res.blob, res.filename || file.sanitizedFilename);
      }
    } catch (err) {
      setLoadError(err instanceof ApiClientError ? err.message : 'Unable to retrieve file.');
    } finally {
      setBusyFileId(null);
    }
  };

  const handleDownloadZip = async () => {
    if (!accessToken || !detail) return;
    setIsDownloadingZip(true);
    setLoadError(null);
    try {
      const res = await downloadAdminRound2TeamZip(detail.teamId, accessToken);
      triggerBlobDownload(
        res.blob,
        res.filename || `${detail.teamRegistrationId}-round2-submission.zip`
      );
    } catch (err) {
      setLoadError(
        err instanceof ApiClientError ? err.message : 'Unable to download submission ZIP archive.'
      );
    } finally {
      setIsDownloadingZip(false);
    }
  };

  const uploadedFiles = detail?.files.filter((f) => f.uploadStatus === 'UPLOADED') ?? [];

  const sameShortlistDecision =
    detail &&
    ((selectedDecision === 'SHORTLISTED' && detail.shortlistedForRound3) ||
      (selectedDecision === 'REJECTED' && detail.round2EligibilityStatus === 'REJECTED'));

  return (
    <>
      <AppModal
        open={open}
        onClose={onClose}
        title={
          detail
            ? `${detail.teamName} (${detail.teamRegistrationId})`
            : 'Round 2 Submission Review'
        }
      >
        {isLoading ? (
          <div style={{ display: 'inline-flex', alignItems: 'center', gap: '10px' }}>
            <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
            <span>Loading team submission, files, and evaluation records...</span>
          </div>
        ) : loadError && !detail ? (
          <AppAlert tone="danger" title="Failed to Load Submission">
            {loadError}
          </AppAlert>
        ) : detail ? (
          <div className="portal-stack" style={{ gap: '18px' }}>
            {loadError && (
              <AppAlert tone="danger" title="Action Error" onDismiss={() => setLoadError(null)}>
                {loadError}
              </AppAlert>
            )}

            {/* Header summary */}
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px', alignItems: 'center' }}>
              <AppBadge tone="blue">{detail.collegeName}</AppBadge>
              <AppBadge tone={detail.submissionStatus ? SUBMISSION_TONE[detail.submissionStatus] ?? 'neutral' : 'neutral'}>
                Submission: {detail.submissionStatus ?? 'NOT_STARTED'}
              </AppBadge>
              <AppBadge tone={detail.shortlistedForRound3 ? 'success' : 'neutral'}>
                {detail.shortlistedForRound3
                  ? 'Shortlisted for Round 3'
                  : detail.round2EligibilityStatus === 'REJECTED'
                    ? 'Rejected for Round 3'
                    : 'Round 3 Decision Pending'}
              </AppBadge>
              {detail.evaluationFinalized && detail.evaluationScore !== null && (
                <AppBadge tone="magenta">
                  Score: {detail.evaluationScore.toFixed(2)} / 100
                </AppBadge>
              )}
            </div>

            {/* Roster */}
            <AppCard variant="panel" accent="blue" padding="md">
              <AppSectionHeader
                eyebrow="TEAM ROSTER"
                title={`Members (${detail.memberCount})`}
                headingAs="h3"
                actions={<Users size={16} color="var(--brand-blue)" aria-hidden="true" />}
              />
              <div className="admin-table-wrap" style={{ marginTop: '10px' }}>
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th>Member</th>
                      <th>Role</th>
                      <th>Department</th>
                      <th>Contact</th>
                    </tr>
                  </thead>
                  <tbody>
                    {detail.members.map((member) => (
                      <tr key={member.participantId}>
                        <td style={{ fontWeight: 600 }}>{member.fullName}</td>
                        <td>
                          <AppBadge tone={member.role === 'LEADER' ? 'blue' : 'neutral'}>
                            {member.role}
                          </AppBadge>
                        </td>
                        <td>{member.department}</td>
                        <td className="mono" style={{ fontSize: '0.8rem' }}>
                          {member.phone} · {member.email}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </AppCard>

            {/* Submission metadata & Files */}
            <AppCard variant="panel" accent="amber" padding="md">
              <AppSectionHeader
                eyebrow="TEAM DELIVERABLE"
                title={detail.submissionTitle || 'No Submission Created Yet'}
                subtitle={
                  detail.submittedAt
                    ? `Submitted ${formatDateTimeDisplay(detail.submittedAt)} by ${detail.submittedByName ?? ''}`
                    : 'Team has not finalized a submission yet.'
                }
                headingAs="h3"
                actions={
                  uploadedFiles.length > 0 && (
                    <AppButton
                      variant="secondary"
                      size="sm"
                      loading={isDownloadingZip}
                      leftIcon={<Archive size={14} />}
                      onClick={() => void handleDownloadZip()}
                    >
                      Download All (.zip)
                    </AppButton>
                  )
                }
              />

              {detail.submissionId && (
                <div className="portal-stack" style={{ gap: '10px', marginTop: '12px' }}>
                  {detail.submissionSummary && (
                    <div className="admin-phase-instructions">
                      <span className="admin-phase-instructions-label">Technical Summary</span>
                      <div style={{ whiteSpace: 'pre-wrap' }}>{detail.submissionSummary}</div>
                    </div>
                  )}
                  {detail.submissionNotes && (
                    <div className="admin-phase-instructions">
                      <span className="admin-phase-instructions-label">Additional Notes</span>
                      <div style={{ whiteSpace: 'pre-wrap' }}>{detail.submissionNotes}</div>
                    </div>
                  )}
                  {detail.deliverableUrl && (
                    <a
                      href={detail.deliverableUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-link ds-focusable"
                    >
                      <span>{detail.deliverableUrl}</span>
                      <ExternalLink size={13} />
                    </a>
                  )}
                </div>
              )}

              <div style={{ marginTop: '14px' }}>
                {detail.files.length === 0 ? (
                  <div style={{ fontSize: '0.86rem', color: 'var(--ink-secondary)' }}>
                    <FileText size={15} style={{ verticalAlign: 'middle', marginRight: '6px' }} />
                    No files uploaded for this team yet.
                  </div>
                ) : (
                  <div className="admin-table-wrap">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>Filename</th>
                          <th>Type</th>
                          <th>Size</th>
                          <th>Status</th>
                          <th>Uploaded</th>
                          <th>Access</th>
                        </tr>
                      </thead>
                      <tbody>
                        {detail.files.map((file) => (
                          <tr key={file.id}>
                            <td>
                              <div style={{ fontWeight: 600 }}>{file.sanitizedFilename}</div>
                              {file.sha256Checksum && (
                                <div className="mono" style={{ fontSize: '0.72rem', color: 'var(--ink-muted)' }}>
                                  SHA-256: {file.sha256Checksum.slice(0, 16)}...
                                </div>
                              )}
                            </td>
                            <td className="mono" style={{ fontSize: '0.78rem' }}>
                              .{file.fileExtension} ({file.detectedMimeType || file.declaredMimeType || 'binary'})
                            </td>
                            <td className="mono">
                              {formatBytesDisplay(file.uploadedSizeBytes ?? file.expectedSizeBytes)}
                            </td>
                            <td>
                              <AppBadge tone={file.uploadStatus === 'UPLOADED' ? 'success' : 'gold'}>
                                {file.uploadStatus}
                              </AppBadge>
                            </td>
                            <td style={{ fontSize: '0.8rem' }}>
                              {file.uploadedAt ? formatDateTimeDisplay(file.uploadedAt) : 'Pending'}
                            </td>
                            <td>
                              {file.uploadStatus === 'UPLOADED' && (
                                <div className="admin-action-row">
                                  {file.previewable && (
                                    <AppButton
                                      variant="secondary"
                                      size="sm"
                                      disabled={busyFileId === file.id}
                                      leftIcon={<Eye size={13} />}
                                      onClick={() => void handleOpenFile(file, true)}
                                    >
                                      Preview
                                    </AppButton>
                                  )}
                                  <AppButton
                                    variant="secondary"
                                    size="sm"
                                    disabled={busyFileId === file.id}
                                    leftIcon={<Download size={13} />}
                                    onClick={() => void handleOpenFile(file, false)}
                                  >
                                    Download
                                  </AppButton>
                                </div>
                              )}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </AppCard>

            {/* Evaluation Form */}
            {detail.submissionId && (
              <AppCard variant="panel" accent="blue" padding="md">
                <AppSectionHeader
                  eyebrow={`EVALUATION RUBRIC · VERSION #${detail.activeCriteria.versionNumber}${
                    detail.activeCriteria.proposedDefault ? ' (PROPOSED DEFAULT)' : ''
                  }`}
                  title="Submission Evaluation"
                  subtitle={`Calculated Weighted Score: ${liveWeightedTotal.toFixed(2)} / 100.00`}
                  headingAs="h3"
                  actions={<ClipboardCheck size={17} color="var(--brand-blue)" aria-hidden="true" />}
                />

                <div className="portal-stack" style={{ gap: '12px', marginTop: '12px' }}>
                  {evalError && (
                    <AppAlert tone="danger" title="Evaluation Failed" onDismiss={() => setEvalError(null)}>
                      {evalError}
                    </AppAlert>
                  )}
                  {evalSuccess && (
                    <AppAlert tone="success" title="Evaluation Saved" onDismiss={() => setEvalSuccess(null)}>
                      {evalSuccess}
                    </AppAlert>
                  )}

                  <div className="admin-table-wrap">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>Criterion</th>
                          <th>Weight</th>
                          <th>Score (Max)</th>
                          <th>Evaluator Comment</th>
                        </tr>
                      </thead>
                      <tbody>
                        {detail.activeCriteria.items.map((item) => (
                          <tr key={item.id}>
                            <td>
                              <div style={{ fontWeight: 600 }}>{item.name}</div>
                              {item.description && (
                                <div style={{ fontSize: '0.78rem', color: 'var(--ink-secondary)' }}>
                                  {item.description}
                                </div>
                              )}
                            </td>
                            <td className="mono">{item.weightPercent}%</td>
                            <td>
                              <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                                <input
                                  type="number"
                                  min={0}
                                  max={item.maxScore}
                                  step={0.5}
                                  className="ds-input"
                                  style={{ width: '90px' }}
                                  value={scoresByItemId[item.id] ?? 0}
                                  onChange={(e) => {
                                    const num = parseFloat(e.target.value);
                                    setScoresByItemId((prev) => ({
                                      ...prev,
                                      [item.id]: Number.isFinite(num) ? num : 0,
                                    }));
                                  }}
                                />
                                <span className="mono" style={{ fontSize: '0.8rem', color: 'var(--ink-muted)' }}>
                                  / {item.maxScore}
                                </span>
                              </div>
                            </td>
                            <td>
                              <input
                                type="text"
                                className="ds-input"
                                maxLength={1000}
                                placeholder="Optional criterion note..."
                                value={commentsByItemId[item.id] ?? ''}
                                onChange={(e) =>
                                  setCommentsByItemId((prev) => ({
                                    ...prev,
                                    [item.id]: e.target.value,
                                  }))
                                }
                              />
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>

                  <div className="ds-field">
                    <label htmlFor="round2-eval-remarks" className="ds-field-label">
                      Overall Evaluation Remarks
                    </label>
                    <textarea
                      id="round2-eval-remarks"
                      className="ds-textarea"
                      rows={2}
                      maxLength={5000}
                      value={evalRemarks}
                      onChange={(e) => setEvalRemarks(e.target.value)}
                      placeholder="Overall technical strengths, feasibility notes, and recommendations..."
                    />
                  </div>

                  <div className="admin-action-row">
                    <AppButton
                      variant="secondary"
                      size="sm"
                      loading={isSavingEval}
                      disabled={isSavingEval}
                      leftIcon={<Save size={14} />}
                      onClick={() => void handleSaveEvaluation(false)}
                    >
                      Save Draft Evaluation
                    </AppButton>
                    <AppButton
                      variant="primary"
                      size="sm"
                      loading={isSavingEval}
                      disabled={isSavingEval}
                      leftIcon={<Send size={14} />}
                      onClick={() => void handleSaveEvaluation(true)}
                    >
                      Finalize Evaluation ({liveWeightedTotal.toFixed(2)} / 100)
                    </AppButton>
                  </div>

                  {detail.evaluationHistory.length > 0 && (
                    <div style={{ marginTop: '6px' }}>
                      <div style={{ fontSize: '0.82rem', fontWeight: 700, marginBottom: '6px', color: 'var(--ink-secondary)' }}>
                        <History size={13} style={{ verticalAlign: 'middle', marginRight: '5px' }} />
                        Evaluation History ({detail.evaluationHistory.length})
                      </div>
                      <AppSpecTable
                        rows={detail.evaluationHistory.map((ev) => ({
                          label: `${ev.evaluationStatus} · Criteria v${ev.criteriaVersionNumber}`,
                          value: `${ev.totalWeightedScore.toFixed(2)} / 100 · by ${ev.evaluatedByAdminUsername} (${formatDateTimeDisplay(
                            ev.finalizedAt ?? ev.updatedAt
                          )})${ev.remarks ? ` — "${ev.remarks}"` : ''}`,
                        }))}
                      />
                    </div>
                  )}
                </div>
              </AppCard>
            )}

            {/* Manual Round 3 Shortlist Control */}
            <AppCard variant="panel" accent="magenta" padding="md">
              <AppSectionHeader
                eyebrow="MANUAL COMMITTEE DECISION"
                title="Round 3 Shortlisting"
                subtitle="Shortlisting is strictly manual and never automatically triggered by evaluation scores."
                headingAs="h3"
                actions={<Award size={17} color="var(--brand-blue)" aria-hidden="true" />}
              />

              <div className="portal-stack" style={{ gap: '12px', marginTop: '12px' }}>
                {shortlistSuccess && (
                  <AppAlert tone="success" title="Decision Recorded" onDismiss={() => setShortlistSuccess(null)}>
                    {shortlistSuccess}
                  </AppAlert>
                )}
                {shortlistError && (
                  <AppAlert tone="danger" title="Shortlist Error" onDismiss={() => setShortlistError(null)}>
                    {shortlistError}
                  </AppAlert>
                )}

                <div className="admin-action-row" role="radiogroup" aria-label="Round 3 shortlist decision">
                  <AppButton
                    variant={selectedDecision === 'SHORTLISTED' ? 'primary' : 'secondary'}
                    size="sm"
                    leftIcon={<CheckCircle2 size={14} />}
                    disabled={isSubmittingShortlist}
                    onClick={() => {
                      setSelectedDecision('SHORTLISTED');
                      setPendingConfirm(false);
                      setShortlistError(null);
                    }}
                  >
                    Shortlist for Round 3
                  </AppButton>
                  <AppButton
                    variant={selectedDecision === 'REJECTED' ? 'danger' : 'secondary'}
                    size="sm"
                    leftIcon={<XCircle size={14} />}
                    disabled={isSubmittingShortlist}
                    onClick={() => {
                      setSelectedDecision('REJECTED');
                      setPendingConfirm(false);
                      setShortlistError(null);
                    }}
                  >
                    Reject for Round 3
                  </AppButton>
                </div>

                <textarea
                  className="ds-textarea"
                  rows={2}
                  maxLength={1000}
                  disabled={isSubmittingShortlist}
                  placeholder="Optional committee remarks recorded in immutable Round 3 shortlist history..."
                  value={shortlistRemarks}
                  onChange={(e) => setShortlistRemarks(e.target.value)}
                />

                {sameShortlistDecision ? (
                  <AppAlert tone="info" title="Current Status Matches Selection">
                    Team already has status{' '}
                    <strong>{detail.shortlistedForRound3 ? 'SHORTLISTED' : 'REJECTED'}</strong> for
                    Round 3. Choose the other option to revise the decision.
                  </AppAlert>
                ) : pendingConfirm ? (
                  <AppAlert
                    tone={selectedDecision === 'SHORTLISTED' ? 'success' : 'warning'}
                    title={`Confirm ${selectedDecision} for Round 3`}
                  >
                    <div className="portal-stack" style={{ gap: '10px' }}>
                      <span>
                        Confirm recording <strong>{selectedDecision}</strong> for{' '}
                        <strong>
                          {detail.teamName} ({detail.teamRegistrationId})
                        </strong>
                        .
                      </span>
                      <div className="admin-action-row">
                        <AppButton
                          variant="secondary"
                          size="sm"
                          disabled={isSubmittingShortlist}
                          onClick={() => setPendingConfirm(false)}
                        >
                          Cancel
                        </AppButton>
                        <AppButton
                          variant={selectedDecision === 'SHORTLISTED' ? 'primary' : 'danger'}
                          size="sm"
                          loading={isSubmittingShortlist}
                          disabled={isSubmittingShortlist}
                          onClick={() => void handleConfirmShortlist()}
                        >
                          Confirm Decision
                        </AppButton>
                      </div>
                    </div>
                  </AppAlert>
                ) : (
                  <div>
                    <AppButton
                      variant={selectedDecision === 'SHORTLISTED' ? 'primary' : 'danger'}
                      size="sm"
                      onClick={() => setPendingConfirm(true)}
                    >
                      {selectedDecision === 'SHORTLISTED'
                        ? 'Proceed to Shortlist for Round 3'
                        : 'Proceed to Reject for Round 3'}
                    </AppButton>
                  </div>
                )}

                {detail.round3ShortlistHistory.length > 0 && (
                  <div>
                    <div style={{ fontSize: '0.82rem', fontWeight: 700, marginBottom: '6px', color: 'var(--ink-secondary)' }}>
                      Round 3 Shortlist Audit History ({detail.round3ShortlistHistory.length})
                    </div>
                    <AppSpecTable
                      rows={detail.round3ShortlistHistory.map((h) => ({
                        label: `${h.decision} (${h.previousStatus ?? 'ELIGIBLE'} → ${h.newStatus})`,
                        value: `by ${h.decidedByAdminUsername} at ${formatDateTimeDisplay(h.decidedAt)}${
                          h.remarks ? ` — "${h.remarks}"` : ''
                        }`,
                      }))}
                    />
                  </div>
                )}
              </div>
            </AppCard>
          </div>
        ) : null}
      </AppModal>

      <AppModal
        open={previewState !== null}
        onClose={() => {
          if (previewState?.url) URL.revokeObjectURL(previewState.url);
          setPreviewState(null);
        }}
        title={previewState?.filename ?? 'Submission File Preview'}
      >
        {previewState && (
          <div>
            {previewState.contentType.includes('pdf') ? (
              <iframe
                title={previewState.filename}
                src={previewState.url}
                style={{ width: '100%', height: '70vh', border: '1px solid var(--border-light)', borderRadius: '8px' }}
              />
            ) : (
              <img
                src={previewState.url}
                alt={previewState.filename}
                style={{ maxWidth: '100%', maxHeight: '70vh', objectFit: 'contain', borderRadius: '8px' }}
              />
            )}
          </div>
        )}
      </AppModal>
    </>
  );
};
