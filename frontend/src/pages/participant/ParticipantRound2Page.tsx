import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowLeft,
  Calendar,
  CheckCircle2,
  Download,
  ExternalLink,
  Eye,
  FileText,
  Lock,
  RefreshCw,
  RotateCcw,
  Save,
  Send,
  ShieldAlert,
  Trash2,
  UploadCloud,
  X,
} from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppModal,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { ApiClientError } from '../../services/apiClient';
import {
  cancelRound2Upload,
  confirmRound2Upload,
  downloadParticipantRound2File,
  finalizeRound2Submission,
  getRound2Workspace,
  initiateRound2Upload,
  removeRound2File,
  retryRound2Upload,
  saveRound2Draft,
  uploadRound2FileChunk,
} from '../../services/round2ParticipantService';
import type {
  Round2ParticipantWorkspace,
  Round2SubmissionFile,
  SubmissionFileUploadStatus,
} from '../../types/round2';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';
import {
  canParticipantManageFiles,
  formatBytesDisplay,
  validateFileAgainstPolicy,
} from '../../utils/round2Validation';

interface ActiveUploadProgress {
  fileId: string;
  filename: string;
  uploadedBytes: number;
  totalBytes: number;
  phase: 'initiating' | 'uploading' | 'confirming';
}

const SUBMISSION_STATUS_TONE: Record<string, AppBadgeTone> = {
  DRAFT: 'gold',
  SUBMITTED: 'blue',
  UNDER_REVIEW: 'magenta',
  EVALUATED: 'success',
};

const FILE_STATUS_TONE: Record<SubmissionFileUploadStatus, AppBadgeTone> = {
  PENDING_UPLOAD: 'gold',
  UPLOADING: 'blue',
  UPLOADED: 'success',
  FAILED: 'danger',
  CANCELLED: 'neutral',
  DELETED: 'neutral',
  REPLACED: 'neutral',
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

export const ParticipantRound2Page: React.FC = () => {
  const { accessToken } = useAuth();

  const [workspace, setWorkspace] = useState<Round2ParticipantWorkspace | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [deniedMessage, setDeniedMessage] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [title, setTitle] = useState('');
  const [summary, setSummary] = useState('');
  const [notes, setNotes] = useState('');
  const [deliverableUrl, setDeliverableUrl] = useState('');

  const [isSavingDraft, setIsSavingDraft] = useState(false);
  const [isFinalizing, setIsFinalizing] = useState(false);
  const [confirmFinalizeOpen, setConfirmFinalizeOpen] = useState(false);
  const [busyFileId, setBusyFileId] = useState<string | null>(null);

  const [uploadProgressMap, setUploadProgressMap] = useState<Record<string, ActiveUploadProgress>>({});
  const [isDragOver, setIsDragOver] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  const [previewState, setPreviewState] = useState<{
    filename: string;
    contentType: string;
    url: string;
  } | null>(null);

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const replaceInputRef = useRef<HTMLInputElement | null>(null);
  const [replaceTargetFileId, setReplaceTargetFileId] = useState<string | null>(null);

  const syncFormFromWorkspace = useCallback((ws: Round2ParticipantWorkspace) => {
    setTitle(ws.submission.title || '');
    setSummary(ws.submission.summary || '');
    setNotes(ws.submission.notes || '');
    setDeliverableUrl(ws.submission.deliverableUrl || '');
  }, []);

  const loadWorkspace = useCallback(
    async (options: { background?: boolean; signal?: AbortSignal } = {}) => {
      if (!accessToken) {
        setIsLoading(false);
        return;
      }

      if (options.background) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setDeniedMessage(null);
      setLoadError(null);

      try {
        const ws = await getRound2Workspace(accessToken, options.signal);
        setWorkspace(ws);
        syncFormFromWorkspace(ws);
      } catch (err) {
        if (options.signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        if (err instanceof ApiClientError && (err.status === 403 || err.status === 404)) {
          setDeniedMessage(
            err.status === 403
              ? 'Round 2 — Engineering Ideation & Design is restricted to teams manually shortlisted from Round 1.'
              : 'Round 2 workspace is not open or published yet.'
          );
          setWorkspace(null);
        } else {
          setLoadError('Unable to load your Round 2 workspace right now. Please try again.');
        }
      } finally {
        if (!options.signal?.aborted) {
          setIsLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [accessToken, syncFormFromWorkspace]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadWorkspace({ signal: controller.signal });
    return () => controller.abort();
  }, [loadWorkspace]);

  useEffect(() => {
    return () => {
      if (previewState?.url) {
        URL.revokeObjectURL(previewState.url);
      }
    };
  }, [previewState]);

  const activeUploads = useMemo(() => Object.values(uploadProgressMap), [uploadProgressMap]);

  const performChunkedUpload = async (
    rawFile: File,
    fileId: string,
    startOffset: number,
    chunkSizeBytes: number
  ) => {
    if (!accessToken) return;
    let offset = startOffset;
    const total = rawFile.size;

    while (offset < total) {
      const nextEnd = Math.min(offset + chunkSizeBytes, total);
      const chunkSlice = rawFile.slice(offset, nextEnd);
      const currentOffset = offset;

      const chunkResult = await uploadRound2FileChunk(
        fileId,
        currentOffset,
        chunkSlice,
        accessToken,
        (loaded) => {
          setUploadProgressMap((prev) => ({
            ...prev,
            [fileId]: {
              fileId,
              filename: rawFile.name,
              uploadedBytes: Math.min(total, currentOffset + loaded),
              totalBytes: total,
              phase: 'uploading',
            },
          }));
        }
      );

      offset = chunkResult.confirmedBytes > currentOffset ? chunkResult.confirmedBytes : nextEnd;
      setUploadProgressMap((prev) => ({
        ...prev,
        [fileId]: {
          fileId,
          filename: rawFile.name,
          uploadedBytes: Math.min(total, offset),
          totalBytes: total,
          phase: offset >= total ? 'confirming' : 'uploading',
        },
      }));
    }

    const updatedWorkspace = await confirmRound2Upload(fileId, accessToken);
    setWorkspace(updatedWorkspace);
    syncFormFromWorkspace(updatedWorkspace);
  };

  const handleUploadFiles = async (selectedFiles: FileList | File[], replacesFileId?: string) => {
    if (!accessToken || !workspace) return;
    if (!workspace.isTeamLeader) {
      setActionError('Only the registered team leader can upload submission files.');
      return;
    }

    setActionError(null);
    setActionSuccess(null);

    const filesArray = Array.from(selectedFiles);
    let currentActiveCount = workspace.submission.activeFileCount;

    for (const file of filesArray) {
      const validationMessage = validateFileAgainstPolicy(
        file,
        workspace.policy,
        currentActiveCount,
        Boolean(replacesFileId)
      );
      if (validationMessage) {
        setActionError(`${file.name}: ${validationMessage}`);
        continue;
      }

      const tempKey = `pending-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
      const idempotencyKey = `${file.name}-${file.size}-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`;

      setUploadProgressMap((prev) => ({
        ...prev,
        [tempKey]: {
          fileId: tempKey,
          filename: file.name,
          uploadedBytes: 0,
          totalBytes: file.size,
          phase: 'initiating',
        },
      }));

      try {
        const init = await initiateRound2Upload(
          {
            filename: file.name,
            expectedSizeBytes: file.size,
            declaredMimeType: file.type || undefined,
            replacesFileId: replacesFileId ?? null,
            idempotencyKey,
          },
          accessToken
        );

        currentActiveCount = init.activeFileCount;
        const realFileId = init.file.id;

        setUploadProgressMap((prev) => {
          const next = { ...prev };
          delete next[tempKey];
          next[realFileId] = {
            fileId: realFileId,
            filename: file.name,
            uploadedBytes: init.confirmedBytes,
            totalBytes: file.size,
            phase: 'uploading',
          };
          return next;
        });

        await performChunkedUpload(file, realFileId, init.confirmedBytes, init.chunkSizeBytes);

        setUploadProgressMap((prev) => {
          const next = { ...prev };
          delete next[realFileId];
          return next;
        });

        setActionSuccess(
          replacesFileId
            ? `Replaced file with "${file.name}" successfully.`
            : `Uploaded "${file.name}" securely to team submission.`
        );
      } catch (err) {
        setUploadProgressMap((prev) => {
          const next = { ...prev };
          delete next[tempKey];
          return next;
        });
        const message =
          err instanceof ApiClientError
            ? err.message
            : `Failed to upload "${file.name}". Please retry.`;
        setActionError(`${file.name}: ${message}`);
        await loadWorkspace({ background: true });
      }
    }
  };

  const handleSaveDraft = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!accessToken || !workspace?.isTeamLeader) return;
    if (!title.trim()) {
      setActionError('Submission title is required to save your draft.');
      return;
    }

    setIsSavingDraft(true);
    setActionError(null);
    setActionSuccess(null);

    try {
      const updated = await saveRound2Draft(
        {
          title: title.trim(),
          summary: summary.trim() || null,
          notes: notes.trim() || null,
          deliverableUrl: deliverableUrl.trim() || null,
        },
        accessToken
      );
      setWorkspace(updated);
      syncFormFromWorkspace(updated);
      setActionSuccess('Draft details saved successfully.');
    } catch (err) {
      setActionError(
        err instanceof ApiClientError ? err.message : 'Unable to save submission draft.'
      );
    } finally {
      setIsSavingDraft(false);
    }
  };

  const handleFinalizeSubmission = async () => {
    if (!accessToken || !workspace?.isTeamLeader) return;
    if (!title.trim()) {
      setActionError('Submission title is required before final submission.');
      setConfirmFinalizeOpen(false);
      return;
    }

    setIsFinalizing(true);
    setActionError(null);
    setActionSuccess(null);

    try {
      const updated = await finalizeRound2Submission(
        {
          title: title.trim(),
          summary: summary.trim() || null,
          notes: notes.trim() || null,
          deliverableUrl: deliverableUrl.trim() || null,
        },
        accessToken
      );
      setWorkspace(updated);
      syncFormFromWorkspace(updated);
      setConfirmFinalizeOpen(false);
      setActionSuccess(
        'Your team’s Round 2 submission has been finalized and locked for organizing committee evaluation.'
      );
    } catch (err) {
      setActionError(
        err instanceof ApiClientError ? err.message : 'Unable to finalize Round 2 submission.'
      );
      setConfirmFinalizeOpen(false);
    } finally {
      setIsFinalizing(false);
    }
  };

  const handleRemoveFile = async (file: Round2SubmissionFile) => {
    if (!accessToken || !workspace?.isTeamLeader) return;
    setBusyFileId(file.id);
    setActionError(null);
    setActionSuccess(null);

    try {
      const updated = await removeRound2File(file.id, accessToken);
      setWorkspace(updated);
      syncFormFromWorkspace(updated);
      setActionSuccess(`Removed "${file.sanitizedFilename}" from submission.`);
    } catch (err) {
      setActionError(
        err instanceof ApiClientError ? err.message : 'Unable to remove selected file.'
      );
    } finally {
      setBusyFileId(null);
    }
  };

  const handleCancelUpload = async (file: Round2SubmissionFile) => {
    if (!accessToken || !workspace?.isTeamLeader) return;
    setBusyFileId(file.id);
    setActionError(null);
    try {
      const updated = await cancelRound2Upload(file.id, accessToken);
      setWorkspace(updated);
      setUploadProgressMap((prev) => {
        const next = { ...prev };
        delete next[file.id];
        return next;
      });
    } catch (err) {
      setActionError(
        err instanceof ApiClientError ? err.message : 'Unable to cancel pending upload.'
      );
    } finally {
      setBusyFileId(null);
    }
  };

  const handleRetryFailedUpload = async (file: Round2SubmissionFile) => {
    if (!accessToken || !workspace?.isTeamLeader) return;
    const picker = document.createElement('input');
    picker.type = 'file';
    picker.onchange = async () => {
      const chosen = picker.files?.[0];
      if (!chosen) return;
      if (chosen.size !== file.expectedSizeBytes || chosen.name !== file.originalFilename) {
        setActionError(
          `To retry this upload slot, select the exact file "${file.originalFilename}" (${formatBytesDisplay(
            file.expectedSizeBytes
          )}), or cancel the failed entry and upload a new file.`
        );
        return;
      }

      setBusyFileId(file.id);
      setActionError(null);
      try {
        const init = await retryRound2Upload(file.id, accessToken);
        await performChunkedUpload(chosen, init.file.id, init.confirmedBytes, init.chunkSizeBytes);
        setUploadProgressMap((prev) => {
          const next = { ...prev };
          delete next[init.file.id];
          return next;
        });
        setActionSuccess(`Retried and uploaded "${chosen.name}" successfully.`);
      } catch (err) {
        setActionError(
          err instanceof ApiClientError ? err.message : `Retry failed for "${chosen.name}".`
        );
        await loadWorkspace({ background: true });
      } finally {
        setBusyFileId(null);
      }
    };
    picker.click();
  };

  const handleOpenFile = async (file: Round2SubmissionFile, inline: boolean) => {
    if (!accessToken) return;
    setBusyFileId(file.id);
    setActionError(null);
    try {
      const result = await downloadParticipantRound2File(file.id, inline, accessToken);
      if (inline && file.previewable) {
        if (previewState?.url) {
          URL.revokeObjectURL(previewState.url);
        }
        const objectUrl = URL.createObjectURL(result.blob);
        setPreviewState({
          filename: result.filename || file.sanitizedFilename,
          contentType: result.contentType || file.detectedMimeType || 'application/octet-stream',
          url: objectUrl,
        });
      } else {
        triggerBlobDownload(result.blob, result.filename || file.sanitizedFilename);
      }
    } catch (err) {
      setActionError(
        err instanceof ApiClientError ? err.message : 'Unable to retrieve the requested file.'
      );
    } finally {
      setBusyFileId(null);
    }
  };

  if (isLoading) {
    return (
      <AppCard variant="surface" accent="amber" padding="lg">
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
          <span>Verifying Round 2 eligibility and loading workspace...</span>
        </div>
      </AppCard>
    );
  }

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="amber" padding="lg">
        <div
          style={{
            display: 'flex',
            flexWrap: 'wrap',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: '10px',
            marginBottom: '16px',
          }}
        >
          <Link to="/participant/rounds" className="inline-link ds-focusable">
            <ArrowLeft size={15} />
            <span>Back to Competition Rounds</span>
          </Link>

          <AppButton
            variant="secondary"
            size="sm"
            loading={isRefreshing}
            leftIcon={<RefreshCw size={14} />}
            onClick={() => void loadWorkspace({ background: true })}
          >
            Refresh Workspace
          </AppButton>
        </div>

        {deniedMessage ? (
          <div className="portal-stack" style={{ gap: '16px' }}>
            <AppSectionHeader
              eyebrow="STAGE 02 · ACCESS CONTROL"
              title="Round 2 — Engineering Ideation & Design"
              headingAs="h1"
              actions={
                <AppBadge tone="danger" icon={<Lock size={12} />}>
                  Access Restricted
                </AppBadge>
              }
            />
            <AppAlert tone="warning" title="Shortlist Eligibility Required">
              {deniedMessage}
            </AppAlert>
          </div>
        ) : loadError || !workspace ? (
          <AppAlert tone="danger" title="Round 2 Status Unavailable">
            {loadError ?? 'Unable to load Round 2 information.'}
          </AppAlert>
        ) : (
          <div className="portal-stack" style={{ gap: '20px' }}>
            <AppSectionHeader
              eyebrow={`STAGE 02 · ${workspace.teamRegistrationId}`}
              title={workspace.phaseTitle}
              subtitle={workspace.phaseDescription ?? undefined}
              headingAs="h1"
              actions={
                <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                  <AppBadge tone="success" dot icon={<CheckCircle2 size={12} />}>
                    Round 1 Shortlisted
                  </AppBadge>
                  <AppBadge tone={SUBMISSION_STATUS_TONE[workspace.submission.status] ?? 'neutral'}>
                    Submission: {workspace.submission.status}
                  </AppBadge>
                  <AppBadge tone={workspace.isTeamLeader ? 'blue' : 'neutral'}>
                    {workspace.isTeamLeader ? 'Team Leader · Manage Access' : 'Team Member · Read-Only'}
                  </AppBadge>
                </div>
              }
            />

            {!workspace.isTeamLeader && (
              <AppAlert tone="info" title="Team Leader Submission Control">
                You are signed in as a team member. Only your registered team leader (
                <strong>{workspace.teamLeaderName}</strong>) can upload, replace, remove, or
                finalize your team&apos;s Round 2 submission. You can view uploaded files and status
                below.
              </AppAlert>
            )}

            {workspace.submission.lockReason && workspace.isTeamLeader && (
              <AppAlert
                tone={workspace.submission.status !== 'DRAFT' ? 'success' : 'warning'}
                title={
                  workspace.submission.status !== 'DRAFT'
                    ? 'Submission Finalized'
                    : 'Submission Window Notice'
                }
              >
                {workspace.submission.lockReason}
              </AppAlert>
            )}

            {workspace.shortlistedForRound3 && (
              <AppAlert tone="success" title="Shortlisted for Round 3 — Simulation & Hardware Challenge">
                Congratulations! Your team has been officially shortlisted for Round 3 by the
                organizing committee.
              </AppAlert>
            )}

            {actionError && (
              <AppAlert tone="danger" title="Submission Action Failed" onDismiss={() => setActionError(null)}>
                {actionError}
              </AppAlert>
            )}

            {actionSuccess && (
              <AppAlert tone="success" title="Update Recorded" onDismiss={() => setActionSuccess(null)}>
                {actionSuccess}
              </AppAlert>
            )}

            <div className="portal-grid-2">
              <AppCard variant="panel" accent="blue" padding="md">
                <AppSectionHeader
                  eyebrow="TEAM & SCHEDULE"
                  title="Round 2 Team Overview"
                  headingAs="h2"
                />
                <div style={{ marginTop: '12px' }}>
                  <AppSpecTable
                    rows={[
                      { label: 'Team Name', value: workspace.teamName },
                      { label: 'Team Registration ID', value: workspace.teamRegistrationId, mono: true },
                      {
                        label: 'Registered Team Leader',
                        value: `${workspace.teamLeaderName} (${workspace.teamLeaderEmail})`,
                      },
                      {
                        label: 'Submission Opens',
                        value: workspace.submissionOpenAt
                          ? formatDateTimeDisplay(workspace.submissionOpenAt)
                          : 'Schedule pending',
                      },
                      {
                        label: 'Submission Deadline',
                        value: workspace.submissionDeadlineAt
                          ? formatDateTimeDisplay(workspace.submissionDeadlineAt)
                          : 'Schedule pending',
                      },
                      { label: 'Official Timezone', value: workspace.timezone, mono: true },
                    ]}
                  />
                </div>
              </AppCard>

              <AppCard variant="panel" accent="amber" padding="md">
                <AppSectionHeader
                  eyebrow="SUBMISSION POLICY"
                  title="Active Upload Rules"
                  headingAs="h2"
                />
                <div style={{ marginTop: '12px' }}>
                  <AppSpecTable
                    rows={[
                      {
                        label: 'Max Individual File Size',
                        value: formatBytesDisplay(workspace.policy.maxFileSizeBytes),
                        mono: true,
                      },
                      {
                        label: 'Files Uploaded / Quota',
                        value: `${workspace.submission.activeFileCount} used of ${workspace.policy.maxFilesPerTeam} max (${workspace.submission.remainingFileSlots} remaining)`,
                        mono: true,
                      },
                      {
                        label: 'Allowed File Extensions',
                        value: workspace.policy.allowedExtensions.map((e) => `.${e}`).join(', '),
                        mono: true,
                      },
                      {
                        label: 'Uploads Status',
                        value: workspace.policy.uploadsEnabled ? 'Enabled' : 'Disabled by Committee',
                      },
                      {
                        label: 'Pre-Submission Controls',
                        value: `Removal: ${
                          workspace.policy.allowFileRemoval ? 'Allowed' : 'Disabled'
                        } · Replacement: ${
                          workspace.policy.allowFileReplacement ? 'Allowed' : 'Disabled'
                        }`,
                      },
                      ...(workspace.policy.prescribedTemplateUrl || workspace.policy.prescribedTemplateName
                        ? [
                            {
                              label: 'Prescribed Template',
                              value: workspace.policy.prescribedTemplateUrl ? (
                                <a
                                  href={workspace.policy.prescribedTemplateUrl}
                                  target="_blank"
                                  rel="noopener noreferrer"
                                  className="inline-link ds-focusable"
                                >
                                  <span>
                                    {workspace.policy.prescribedTemplateName || 'Download Submission Template'}
                                  </span>
                                  <ExternalLink size={13} />
                                </a>
                              ) : (
                                workspace.policy.prescribedTemplateName
                              ),
                            },
                          ]
                        : []),
                    ]}
                  />
                </div>
              </AppCard>
            </div>

            {workspace.instructions && (
              <AppCard
                variant="panel"
                accent="blue"
                padding="md"
                header={
                  <AppSectionHeader
                    eyebrow="GUIDELINES"
                    title="Round 2 Competition Instructions"
                    headingAs="h2"
                  />
                }
              >
                <p
                  style={{
                    margin: 0,
                    fontSize: '0.92rem',
                    lineHeight: 1.65,
                    color: 'var(--ink-secondary)',
                    whiteSpace: 'pre-wrap',
                  }}
                >
                  {workspace.instructions}
                </p>
              </AppCard>
            )}

            <AppCard
              variant="panel"
              accent="amber"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="DESIGN BRIEF"
                  title={workspace.problemStatementTitle ?? 'Round 2 Problem Statement'}
                  headingAs="h2"
                  actions={<Calendar size={17} color="var(--event-amber)" aria-hidden="true" />}
                />
              }
            >
              {workspace.problemStatementContent ? (
                <p
                  style={{
                    margin: 0,
                    fontSize: '0.94rem',
                    lineHeight: 1.7,
                    color: 'var(--ink-primary)',
                    whiteSpace: 'pre-wrap',
                  }}
                >
                  {workspace.problemStatementContent}
                </p>
              ) : (
                <AppAlert tone="info" title="Problem Statement Pending Publication">
                  Your team is officially shortlisted for Round 2. The official Round 2 problem
                  statement will appear here once published by the organizing committee.
                </AppAlert>
              )}
            </AppCard>

            {/* Submission Metadata Form */}
            <AppCard
              variant="panel"
              accent="blue"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="TEAM DELIVERABLE"
                  title="Project Overview & Draft Details"
                  subtitle={
                    workspace.submission.submittedAt
                      ? `Submitted ${formatDateTimeDisplay(workspace.submission.submittedAt)} by ${
                          workspace.submission.submittedByName ?? workspace.teamLeaderName
                        }`
                      : 'Provide your engineering concept title and summary before finalizing.'
                  }
                  headingAs="h2"
                />
              }
            >
              <form className="ds-form" onSubmit={(e) => void handleSaveDraft(e)}>
                <AppInput
                  name="submissionTitle"
                  label="Engineering Concept / Project Title"
                  placeholder="e.g., Adaptive Regenerative Braking Actuator for EVs"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  disabled={!canParticipantManageFiles(workspace) || isSavingDraft || isFinalizing}
                  required
                />

                <div className="ds-field">
                  <label htmlFor="round2-summary" className="ds-field-label">
                    Technical Summary & Methodology
                  </label>
                  <textarea
                    id="round2-summary"
                    className="ds-textarea"
                    rows={4}
                    maxLength={10000}
                    placeholder="Summarize problem analysis, working principle, material selection, feasibility, and expected performance..."
                    value={summary}
                    onChange={(e) => setSummary(e.target.value)}
                    disabled={!canParticipantManageFiles(workspace) || isSavingDraft || isFinalizing}
                  />
                </div>

                <div className="ds-form-grid-2">
                  <div className="ds-field">
                    <label htmlFor="round2-notes" className="ds-field-label">
                      Additional Notes for Evaluators (Optional)
                    </label>
                    <textarea
                      id="round2-notes"
                      className="ds-textarea"
                      rows={2}
                      maxLength={5000}
                      placeholder="Any software versions used for CAD/FEA files, assembly notes, or remarks..."
                      value={notes}
                      onChange={(e) => setNotes(e.target.value)}
                      disabled={!canParticipantManageFiles(workspace) || isSavingDraft || isFinalizing}
                    />
                  </div>

                  <AppInput
                    name="deliverableUrl"
                    label="Supplementary Reference Link (Optional)"
                    placeholder="https://..."
                    value={deliverableUrl}
                    onChange={(e) => setDeliverableUrl(e.target.value)}
                    disabled={!canParticipantManageFiles(workspace) || isSavingDraft || isFinalizing}
                  />
                </div>

                {workspace.isTeamLeader && workspace.submission.canEditDraft && (
                  <div className="admin-action-row">
                    <AppButton
                      type="submit"
                      variant="secondary"
                      size="sm"
                      loading={isSavingDraft}
                      disabled={isSavingDraft || isFinalizing}
                      leftIcon={<Save size={14} />}
                    >
                      Save Draft
                    </AppButton>
                  </div>
                )}
              </form>
            </AppCard>

            {/* Team Leader Upload Dropzone & Uploaded Files */}
            <AppCard
              variant="panel"
              accent="amber"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="PRIVATE TEAM STORAGE"
                  title={`Submission Files (${workspace.submission.uploadedFileCount} Uploaded · ${workspace.submission.remainingFileSlots} Slot${
                    workspace.submission.remainingFileSlots === 1 ? '' : 's'
                  } Left)`}
                  subtitle="Files are stored privately for organizing committee review."
                  headingAs="h2"
                />
              }
            >
              <div className="portal-stack" style={{ gap: '16px' }}>
                {workspace.isTeamLeader && workspace.submission.canUploadFiles && (
                  <>
                    <div
                      role="button"
                      tabIndex={0}
                      onDragOver={(e) => {
                        e.preventDefault();
                        setIsDragOver(true);
                      }}
                      onDragLeave={() => setIsDragOver(false)}
                      onDrop={(e) => {
                        e.preventDefault();
                        setIsDragOver(false);
                        if (e.dataTransfer.files?.length) {
                          void handleUploadFiles(e.dataTransfer.files);
                        }
                      }}
                      onClick={() => fileInputRef.current?.click()}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' || e.key === ' ') {
                          e.preventDefault();
                          fileInputRef.current?.click();
                        }
                      }}
                      style={{
                        border: `2px dashed ${isDragOver ? 'var(--brand-blue)' : 'var(--border-medium)'}`,
                        borderRadius: '12px',
                        padding: '24px 18px',
                        textAlign: 'center',
                        background: isDragOver ? 'rgba(37, 99, 235, 0.05)' : 'var(--bg-soft)',
                        cursor: workspace.submission.remainingFileSlots > 0 ? 'pointer' : 'not-allowed',
                      }}
                    >
                      <UploadCloud
                        size={28}
                        color="var(--brand-blue)"
                        style={{ marginBottom: '8px' }}
                        aria-hidden="true"
                      />
                      <div style={{ fontWeight: 600, fontSize: '0.95rem', color: 'var(--ink-primary)' }}>
                        Drag & drop engineering files here, or click to browse
                      </div>
                      <div style={{ fontSize: '0.82rem', color: 'var(--ink-secondary)', marginTop: '4px' }}>
                        Allowed: {workspace.policy.allowedExtensions.map((e) => `.${e}`).join(', ')} · Max{' '}
                        {formatBytesDisplay(workspace.policy.maxFileSizeBytes)} per file ·{' '}
                        {workspace.submission.remainingFileSlots} slot(s) remaining
                      </div>
                    </div>

                    <input
                      ref={fileInputRef}
                      type="file"
                      multiple
                      style={{ display: 'none' }}
                      accept={workspace.policy.allowedExtensions.map((e) => `.${e}`).join(',')}
                      onChange={(e) => {
                        if (e.target.files?.length) {
                          void handleUploadFiles(e.target.files);
                        }
                        e.target.value = '';
                      }}
                    />

                    <input
                      ref={replaceInputRef}
                      type="file"
                      style={{ display: 'none' }}
                      accept={workspace.policy.allowedExtensions.map((e) => `.${e}`).join(',')}
                      onChange={(e) => {
                        const chosen = e.target.files;
                        if (chosen?.length && replaceTargetFileId) {
                          void handleUploadFiles(chosen, replaceTargetFileId);
                        }
                        setReplaceTargetFileId(null);
                        e.target.value = '';
                      }}
                    />
                  </>
                )}

                {activeUploads.length > 0 && (
                  <div className="portal-stack" style={{ gap: '10px' }}>
                    {activeUploads.map((item) => {
                      const pct =
                        item.totalBytes > 0
                          ? Math.min(100, Math.round((item.uploadedBytes / item.totalBytes) * 100))
                          : 0;
                      return (
                        <div
                          key={item.fileId}
                          style={{
                            padding: '12px 14px',
                            borderRadius: '10px',
                            border: '1px solid var(--border-light)',
                            background: '#ffffff',
                          }}
                        >
                          <div
                            style={{
                              display: 'flex',
                              justifyContent: 'space-between',
                              alignItems: 'center',
                              gap: '10px',
                              fontSize: '0.86rem',
                              marginBottom: '6px',
                            }}
                          >
                            <strong>{item.filename}</strong>
                            <span className="mono" style={{ color: 'var(--ink-secondary)' }}>
                              {item.phase === 'initiating'
                                ? 'Initializing...'
                                : item.phase === 'confirming'
                                  ? 'Verifying upload...'
                                  : `${pct}% (${formatBytesDisplay(item.uploadedBytes)} / ${formatBytesDisplay(
                                      item.totalBytes
                                    )})`}
                            </span>
                          </div>
                          <div
                            style={{
                              height: '7px',
                              borderRadius: '999px',
                              background: 'var(--bg-soft)',
                              overflow: 'hidden',
                            }}
                          >
                            <div
                              style={{
                                width: `${pct}%`,
                                height: '100%',
                                background: 'var(--brand-blue)',
                                transition: 'width 0.2s ease',
                              }}
                            />
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}

                {workspace.submission.files.length === 0 ? (
                  <div className="admin-empty-state" role="status">
                    <div className="admin-empty-icon" aria-hidden="true">
                      <FileText size={20} />
                    </div>
                    <h3 className="admin-empty-title">No submission files uploaded yet</h3>
                    <p className="admin-empty-copy">
                      {workspace.isTeamLeader
                        ? 'Upload your engineering proposal, sketches, drawings, CAD models, and analysis reports above.'
                        : 'Files uploaded by your team leader will appear here.'}
                    </p>
                  </div>
                ) : (
                  <div className="admin-table-wrap">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>File</th>
                          <th>Type</th>
                          <th>Size</th>
                          <th>Status</th>
                          <th>Uploaded</th>
                          <th>Actions</th>
                        </tr>
                      </thead>
                      <tbody>
                        {workspace.submission.files.map((file) => {
                          const isBusy = busyFileId === file.id;
                          return (
                            <tr key={file.id}>
                              <td>
                                <div style={{ fontWeight: 600 }}>{file.sanitizedFilename}</div>
                                {file.failureReason && (
                                  <div style={{ fontSize: '0.78rem', color: 'var(--ds-danger-ink)', marginTop: '3px' }}>
                                    {file.failureReason}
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
                                <AppBadge tone={FILE_STATUS_TONE[file.uploadStatus]}>
                                  {file.uploadStatus}
                                </AppBadge>
                              </td>
                              <td style={{ fontSize: '0.82rem' }}>
                                {file.uploadedAt
                                  ? formatDateTimeDisplay(file.uploadedAt)
                                  : formatDateTimeDisplay(file.uploadInitializedAt)}
                              </td>
                              <td>
                                <div className="admin-action-row">
                                  {file.uploadStatus === 'UPLOADED' && file.previewable && (
                                    <AppButton
                                      variant="secondary"
                                      size="sm"
                                      disabled={isBusy}
                                      leftIcon={<Eye size={13} />}
                                      onClick={() => void handleOpenFile(file, true)}
                                    >
                                      Preview
                                    </AppButton>
                                  )}
                                  {file.uploadStatus === 'UPLOADED' && (
                                    <AppButton
                                      variant="secondary"
                                      size="sm"
                                      disabled={isBusy}
                                      leftIcon={<Download size={13} />}
                                      onClick={() => void handleOpenFile(file, false)}
                                    >
                                      Download
                                    </AppButton>
                                  )}
                                  {workspace.isTeamLeader &&
                                    file.uploadStatus === 'UPLOADED' &&
                                    workspace.submission.canReplaceFiles && (
                                      <AppButton
                                        variant="secondary"
                                        size="sm"
                                        disabled={isBusy}
                                        leftIcon={<RefreshCw size={13} />}
                                        onClick={() => {
                                          setReplaceTargetFileId(file.id);
                                          replaceInputRef.current?.click();
                                        }}
                                      >
                                        Replace
                                      </AppButton>
                                    )}
                                  {workspace.isTeamLeader &&
                                    file.uploadStatus === 'UPLOADED' &&
                                    workspace.submission.canRemoveFiles && (
                                      <AppButton
                                        variant="danger"
                                        size="sm"
                                        loading={isBusy}
                                        disabled={isBusy}
                                        leftIcon={<Trash2 size={13} />}
                                        onClick={() => void handleRemoveFile(file)}
                                      >
                                        Remove
                                      </AppButton>
                                    )}
                                  {workspace.isTeamLeader && file.uploadStatus === 'FAILED' && (
                                    <AppButton
                                      variant="primary"
                                      size="sm"
                                      disabled={isBusy}
                                      leftIcon={<RotateCcw size={13} />}
                                      onClick={() => void handleRetryFailedUpload(file)}
                                    >
                                      Retry
                                    </AppButton>
                                  )}
                                  {workspace.isTeamLeader &&
                                    (file.uploadStatus === 'FAILED' ||
                                      file.uploadStatus === 'PENDING_UPLOAD' ||
                                      file.uploadStatus === 'UPLOADING') && (
                                      <AppButton
                                        variant="secondary"
                                        size="sm"
                                        disabled={isBusy}
                                        leftIcon={<X size={13} />}
                                        onClick={() => void handleCancelUpload(file)}
                                      >
                                        Cancel
                                      </AppButton>
                                    )}
                                </div>
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                )}

                {/* Final Submission Action (Team Leader only) */}
                {workspace.isTeamLeader && workspace.submission.canEditDraft && (
                  <div
                    style={{
                      paddingTop: '14px',
                      borderTop: '1px solid var(--border-light)',
                      display: 'flex',
                      flexWrap: 'wrap',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: '12px',
                    }}
                  >
                    <div style={{ fontSize: '0.86rem', color: 'var(--ink-secondary)' }}>
                      Once finalized, your submission is locked for committee review and files cannot
                      be changed.
                    </div>
                    <AppButton
                      variant="primary"
                      size="md"
                      disabled={!workspace.submission.canFinalize || isFinalizing || activeUploads.length > 0}
                      leftIcon={<Send size={15} />}
                      onClick={() => setConfirmFinalizeOpen(true)}
                    >
                      Finalize & Submit Round 2
                    </AppButton>
                  </div>
                )}
              </div>
            </AppCard>
          </div>
        )}
      </AppCard>

      {/* Finalize confirmation modal */}
      <AppModal
        open={confirmFinalizeOpen}
        onClose={() => !isFinalizing && setConfirmFinalizeOpen(false)}
        title="Confirm Final Round 2 Submission"
        footer={
          <div className="admin-action-row">
            <AppButton
              variant="secondary"
              size="sm"
              disabled={isFinalizing}
              onClick={() => setConfirmFinalizeOpen(false)}
            >
              Cancel
            </AppButton>
            <AppButton
              variant="primary"
              size="sm"
              loading={isFinalizing}
              disabled={isFinalizing}
              leftIcon={<Send size={14} />}
              onClick={() => void handleFinalizeSubmission()}
            >
              Confirm Final Submission
            </AppButton>
          </div>
        }
      >
        <div className="portal-stack" style={{ gap: '12px' }}>
          <AppAlert tone="warning" title="Final Submission Locks Edits">
            Submitting locks your project title, summary, and{' '}
            <strong>{workspace?.submission.uploadedFileCount ?? 0} uploaded file(s)</strong> for
            Round 2 evaluation. You will not be able to add, replace, or remove files afterward.
          </AppAlert>
          <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--ink-secondary)' }}>
            Proceed with final submission for team{' '}
            <strong>
              {workspace?.teamName} ({workspace?.teamRegistrationId})
            </strong>
            ?
          </p>
        </div>
      </AppModal>

      {/* Authorized File Preview Modal */}
      <AppModal
        open={previewState !== null}
        onClose={() => {
          if (previewState?.url) URL.revokeObjectURL(previewState.url);
          setPreviewState(null);
        }}
        title={previewState?.filename ?? 'File Preview'}
      >
        {previewState && (
          <div className="portal-stack" style={{ gap: '12px' }}>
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
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '0.8rem', color: 'var(--ink-muted)' }}>
              <ShieldAlert size={14} aria-hidden="true" />
              <span>Authorized private preview session.</span>
            </div>
          </div>
        )}
      </AppModal>
    </div>
  );
};

export default ParticipantRound2Page;
