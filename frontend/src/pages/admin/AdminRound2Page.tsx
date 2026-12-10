import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  Download,
  Eye,
  FileSpreadsheet,
  FolderKanban,
  Plus,
  RefreshCw,
  Save,
  SlidersHorizontal,
  Trash2,
} from 'lucide-react';
import { AdminRound2ReviewModal } from '../../components/admin/AdminRound2ReviewModal';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppSectionHeader,
  AppSelect,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { ApiClientError } from '../../services/apiClient';
import {
  exportRound3ShortlistedExcel,
  getAdminRound2Criteria,
  getAdminRound2Policy,
  listAdminRound2CriteriaVersions,
  listAdminRound2Submissions,
  updateAdminRound2Criteria,
  updateAdminRound2Policy,
} from '../../services/round2AdminService';
import type {
  AdminRound2TeamListResponse,
  EvaluationCriteriaVersion,
  Round2Policy,
} from '../../types/round2';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';
import { computeTotalCriteriaWeight, formatBytesDisplay } from '../../utils/round2Validation';

type ActiveTab = 'submissions' | 'policy' | 'criteria';

const PAGE_SIZE = 25;

const SUBMISSION_STATUS_FILTER_OPTIONS = [
  { value: 'ALL', label: 'All Submission Statuses' },
  { value: 'NOT_STARTED', label: 'Not Started' },
  { value: 'DRAFT', label: 'Draft Saved' },
  { value: 'SUBMITTED', label: 'Submitted' },
  { value: 'UNDER_REVIEW', label: 'Under Review' },
  { value: 'EVALUATED', label: 'Evaluated' },
];

const SHORTLIST_FILTER_OPTIONS = [
  { value: 'ALL', label: 'All Round 3 Statuses' },
  { value: 'SHORTLISTED', label: 'Shortlisted for Round 3' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'PENDING_REVIEW', label: 'Pending Decision' },
];

const SUBMISSION_TONE: Record<string, AppBadgeTone> = {
  DRAFT: 'gold',
  SUBMITTED: 'blue',
  UNDER_REVIEW: 'magenta',
  EVALUATED: 'success',
};

const FORMAT_PRESETS: Array<{ label: string; ext: string; mimes: string[] }> = [
  { label: 'PDF (.pdf)', ext: 'pdf', mimes: ['application/pdf'] },
  { label: 'PNG (.png)', ext: 'png', mimes: ['image/png'] },
  { label: 'JPEG (.jpg/.jpeg)', ext: 'jpg', mimes: ['image/jpeg'] },
  {
    label: 'Word (.docx)',
    ext: 'docx',
    mimes: ['application/vnd.openxmlformats-officedocument.wordprocessingml.document'],
  },
  {
    label: 'PowerPoint (.pptx)',
    ext: 'pptx',
    mimes: ['application/vnd.openxmlformats-officedocument.presentationml.presentation'],
  },
  {
    label: 'Excel (.xlsx)',
    ext: 'xlsx',
    mimes: ['application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'],
  },
  { label: 'ZIP (.zip)', ext: 'zip', mimes: ['application/zip', 'application/x-zip-compressed'] },
  { label: 'STEP CAD (.step/.stp)', ext: 'step', mimes: ['application/step', 'model/step', 'application/octet-stream'] },
  { label: 'STL Mesh (.stl)', ext: 'stl', mimes: ['application/sla', 'model/stl', 'application/octet-stream'] },
  { label: 'IGES CAD (.iges/.igs)', ext: 'iges', mimes: ['model/iges', 'application/octet-stream'] },
];

function triggerBlobDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1500);
}

export const AdminRound2Page: React.FC = () => {
  const { accessToken } = useAdminAuth();

  const [activeTab, setActiveTab] = useState<ActiveTab>('submissions');

  // Submissions tab state
  const [searchInput, setSearchInput] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [selectedCollege, setSelectedCollege] = useState('');
  const [submissionStatus, setSubmissionStatus] = useState('ALL');
  const [shortlistStatus, setShortlistStatus] = useState('ALL');
  const [page, setPage] = useState(0);
  const [listData, setListData] = useState<AdminRound2TeamListResponse | null>(null);
  const [isLoadingList, setIsLoadingList] = useState(true);
  const [listError, setListError] = useState<string | null>(null);
  const [reviewTeamId, setReviewTeamId] = useState<string | null>(null);
  const [isExporting, setIsExporting] = useState(false);

  // Policy tab state
  const [policy, setPolicy] = useState<Round2Policy | null>(null);
  const [maxSizeMb, setMaxSizeMb] = useState('50');
  const [maxFiles, setMaxFiles] = useState('10');
  const [extensions, setExtensions] = useState<string[]>([]);
  const [mimeTypes, setMimeTypes] = useState<string[]>([]);
  const [newExtension, setNewExtension] = useState('');
  const [newMimeType, setNewMimeType] = useState('');
  const [uploadsEnabled, setUploadsEnabled] = useState(true);
  const [allowFileRemoval, setAllowFileRemoval] = useState(true);
  const [allowFileReplacement, setAllowFileReplacement] = useState(true);
  const [templateName, setTemplateName] = useState('');
  const [templateUrl, setTemplateUrl] = useState('');
  const [isSavingPolicy, setIsSavingPolicy] = useState(false);
  const [policyMessage, setPolicyMessage] = useState<string | null>(null);
  const [policyError, setPolicyError] = useState<string | null>(null);

  // Criteria tab state
  const [activeCriteria, setActiveCriteria] = useState<EvaluationCriteriaVersion | null>(null);
  const [criteriaVersions, setCriteriaVersions] = useState<EvaluationCriteriaVersion[]>([]);
  const [criteriaNotes, setCriteriaNotes] = useState('');
  const [criteriaRows, setCriteriaRows] = useState<
    Array<{ name: string; description: string; weightPercent: number; maxScore: number }>
  >([]);
  const [isSavingCriteria, setIsSavingCriteria] = useState(false);
  const [criteriaMessage, setCriteriaMessage] = useState<string | null>(null);
  const [criteriaError, setCriteriaError] = useState<string | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const loadSubmissions = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken) return;
      setIsLoadingList(true);
      setListError(null);
      try {
        const res = await listAdminRound2Submissions(
          {
            search: debouncedSearch,
            college: selectedCollege,
            submissionStatus,
            shortlistStatus,
            page,
            size: PAGE_SIZE,
          },
          accessToken,
          signal
        );
        setListData(res);
      } catch (err) {
        if (signal?.aborted) return;
        setListError(
          err instanceof ApiClientError ? err.message : 'Unable to load Round 2 submissions.'
        );
      } finally {
        if (!signal?.aborted) setIsLoadingList(false);
      }
    },
    [accessToken, debouncedSearch, selectedCollege, submissionStatus, shortlistStatus, page]
  );

  const loadPolicyAndCriteria = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken) return;
      try {
        const [pol, crit, versions] = await Promise.all([
          getAdminRound2Policy(accessToken, signal),
          getAdminRound2Criteria(accessToken, signal),
          listAdminRound2CriteriaVersions(accessToken, signal),
        ]);
        setPolicy(pol);
        setMaxSizeMb(String(Math.round((pol.maxFileSizeBytes / (1024 * 1024)) * 100) / 100));
        setMaxFiles(String(pol.maxFilesPerTeam));
        setExtensions(pol.allowedExtensions);
        setMimeTypes(pol.allowedMimeTypes);
        setUploadsEnabled(pol.uploadsEnabled);
        setAllowFileRemoval(pol.allowFileRemoval);
        setAllowFileReplacement(pol.allowFileReplacement);
        setTemplateName(pol.prescribedTemplateName ?? '');
        setTemplateUrl(pol.prescribedTemplateUrl ?? '');

        setActiveCriteria(crit);
        setCriteriaVersions(versions);
        setCriteriaNotes(crit.notes ?? '');
        setCriteriaRows(
          crit.items.map((i) => ({
            name: i.name,
            description: i.description ?? '',
            weightPercent: i.weightPercent,
            maxScore: i.maxScore,
          }))
        );
      } catch (err) {
        if (signal?.aborted) return;
        const msg =
          err instanceof ApiClientError ? err.message : 'Unable to load Round 2 configuration.';
        setPolicyError(msg);
        setCriteriaError(msg);
      }
    },
    [accessToken]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadSubmissions(controller.signal);
    return () => controller.abort();
  }, [loadSubmissions]);

  useEffect(() => {
    const controller = new AbortController();
    void loadPolicyAndCriteria(controller.signal);
    return () => controller.abort();
  }, [loadPolicyAndCriteria]);

  const totalCriteriaWeight = useMemo(
    () => computeTotalCriteriaWeight(criteriaRows),
    [criteriaRows]
  );

  const handleSavePolicy = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!accessToken) return;
    setPolicyError(null);
    setPolicyMessage(null);

    const parsedMb = parseFloat(maxSizeMb);
    const parsedMaxFiles = parseInt(maxFiles, 10);
    if (!Number.isFinite(parsedMb) || parsedMb <= 0) {
      setPolicyError('Maximum individual file size (MB) must be greater than 0.');
      return;
    }
    if (!Number.isFinite(parsedMaxFiles) || parsedMaxFiles <= 0) {
      setPolicyError('Maximum files per team must be at least 1.');
      return;
    }
    if (extensions.length === 0 || mimeTypes.length === 0) {
      setPolicyError('Configure at least one allowed extension and one allowed MIME type.');
      return;
    }

    setIsSavingPolicy(true);
    try {
      const updated = await updateAdminRound2Policy(
        {
          maxFileSizeBytes: Math.round(parsedMb * 1024 * 1024),
          maxFilesPerTeam: parsedMaxFiles,
          allowedExtensions: extensions,
          allowedMimeTypes: mimeTypes,
          uploadsEnabled,
          allowFileRemoval,
          allowFileReplacement,
          prescribedTemplateName: templateName.trim() || null,
          prescribedTemplateUrl: templateUrl.trim() || null,
        },
        accessToken
      );
      setPolicy(updated);
      setExtensions(updated.allowedExtensions);
      setMimeTypes(updated.allowedMimeTypes);
      setPolicyMessage('Round 2 upload policy saved and applied immediately to upcoming uploads.');
    } catch (err) {
      setPolicyError(
        err instanceof ApiClientError ? err.message : 'Unable to save Round 2 upload policy.'
      );
    } finally {
      setIsSavingPolicy(false);
    }
  };

  const handleSaveCriteria = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!accessToken) return;
    setCriteriaError(null);
    setCriteriaMessage(null);

    if (Math.abs(totalCriteriaWeight - 100) > 0.001) {
      setCriteriaError(`Total weight of all criteria must equal 100% (currently ${totalCriteriaWeight}%).`);
      return;
    }

    setIsSavingCriteria(true);
    try {
      const saved = await updateAdminRound2Criteria(
        {
          notes: criteriaNotes.trim() || null,
          items: criteriaRows.map((row) => ({
            name: row.name.trim(),
            description: row.description.trim() || null,
            weightPercent: Number(row.weightPercent),
            maxScore: Number(row.maxScore),
          })),
        },
        accessToken
      );
      setActiveCriteria(saved);
      setCriteriaMessage(
        `Saved evaluation criteria Version #${saved.versionNumber}. Earlier evaluations retain their historical criteria versions.`
      );
      await loadPolicyAndCriteria();
    } catch (err) {
      setCriteriaError(
        err instanceof ApiClientError ? err.message : 'Unable to update evaluation criteria.'
      );
    } finally {
      setIsSavingCriteria(false);
    }
  };

  const handleExportShortlisted = async () => {
    if (!accessToken) return;
    setIsExporting(true);
    setListError(null);
    try {
      const result = await exportRound3ShortlistedExcel(accessToken);
      triggerBlobDownload(
        result.blob,
        result.filename || 'thiran-2027-round3-shortlisted-teams.xlsx'
      );
    } catch (err) {
      setListError(
        err instanceof ApiClientError ? err.message : 'Unable to export Round 3 shortlisted Excel.'
      );
    } finally {
      setIsExporting(false);
    }
  };

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="STAGE 02 · IDEATION & DESIGN"
          title="Round 2 Administration & Review"
          subtitle="Manage upload policies, review team Drive submissions, evaluate deliverables, shortlist teams for Round 3, and export shortlisted rosters."
          headingAs="h2"
          actions={
            <div className="admin-action-row">
              <AppButton
                variant="primary"
                size="sm"
                loading={isExporting}
                leftIcon={<FileSpreadsheet size={14} />}
                onClick={() => void handleExportShortlisted()}
              >
                Export Round 3 Shortlisted (.xlsx)
              </AppButton>
              <AppButton
                variant="secondary"
                size="sm"
                leftIcon={<RefreshCw size={14} />}
                onClick={() => {
                  void loadSubmissions();
                  void loadPolicyAndCriteria();
                }}
              >
                Refresh
              </AppButton>
            </div>
          }
        />

        <div className="admin-tab-bar" role="tablist" style={{ marginTop: '18px' }}>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'submissions'}
            className={`admin-tab-btn ds-focusable ${activeTab === 'submissions' ? 'active' : ''}`}
            onClick={() => setActiveTab('submissions')}
          >
            <FolderKanban size={15} />
            <span>Team Submissions & Review</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'policy'}
            className={`admin-tab-btn ds-focusable ${activeTab === 'policy' ? 'active' : ''}`}
            onClick={() => setActiveTab('policy')}
          >
            <SlidersHorizontal size={15} />
            <span>Upload Policy</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'criteria'}
            className={`admin-tab-btn ds-focusable ${activeTab === 'criteria' ? 'active' : ''}`}
            onClick={() => setActiveTab('criteria')}
          >
            <Download size={15} />
            <span>Evaluation Criteria</span>
          </button>
        </div>
      </AppCard>

      {activeTab === 'submissions' && (
        <div className="portal-stack">
          {listData && (
            <div className="admin-stat-grid">
              <AppCard variant="panel" accent="blue" padding="md">
                <div className="admin-stat-label">Eligible Round 2 Teams</div>
                <div className="admin-stat-value">{listData.totalEligibleTeams}</div>
              </AppCard>
              <AppCard variant="panel" accent="blue" padding="md">
                <div className="admin-stat-label">Submitted / Reviewed</div>
                <div className="admin-stat-value">{listData.submittedCount}</div>
              </AppCard>
              <AppCard variant="panel" accent="amber" padding="md">
                <div className="admin-stat-label">Drafts / Not Started</div>
                <div className="admin-stat-value">
                  {listData.draftCount + listData.notStartedCount}
                </div>
              </AppCard>
              <AppCard variant="panel" accent="magenta" padding="md">
                <div className="admin-stat-label">Shortlisted for Round 3</div>
                <div className="admin-stat-value">{listData.shortlistedForRound3Count}</div>
              </AppCard>
            </div>
          )}

          <AppCard variant="surface" accent="blue" padding="lg">
            <div className="ds-form-grid-2" style={{ marginBottom: '16px' }}>
              <AppInput
                name="search"
                label="Search Teams"
                placeholder="Team name, registration ID, or leader..."
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
              />
              <AppSelect
                name="college"
                label="Filter by College"
                value={selectedCollege}
                onChange={(e) => {
                  setSelectedCollege(e.target.value);
                  setPage(0);
                }}
                options={[
                  { value: '', label: 'All Colleges' },
                  ...(listData?.availableColleges ?? []).map((c) => ({ value: c, label: c })),
                ]}
              />
              <AppSelect
                name="submissionStatus"
                label="Submission Status"
                value={submissionStatus}
                onChange={(e) => {
                  setSubmissionStatus(e.target.value);
                  setPage(0);
                }}
                options={SUBMISSION_STATUS_FILTER_OPTIONS}
              />
              <AppSelect
                name="shortlistStatus"
                label="Round 3 Shortlist Status"
                value={shortlistStatus}
                onChange={(e) => {
                  setShortlistStatus(e.target.value);
                  setPage(0);
                }}
                options={SHORTLIST_FILTER_OPTIONS}
              />
            </div>

            {listError && (
              <AppAlert tone="danger" title="Unable to Load Teams" onDismiss={() => setListError(null)}>
                {listError}
              </AppAlert>
            )}

            {isLoadingList ? (
              <div style={{ display: 'inline-flex', alignItems: 'center', gap: '10px' }}>
                <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
                <span>Loading eligible Round 2 teams...</span>
              </div>
            ) : !listData || listData.teams.length === 0 ? (
              <div className="admin-empty-state" role="status">
                <h3 className="admin-empty-title">No eligible Round 2 teams found</h3>
                <p className="admin-empty-copy">
                  Teams manually shortlisted from Round 1 appear here once shortlisted.
                </p>
              </div>
            ) : (
              <>
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>Team</th>
                        <th>College</th>
                        <th>Team Leader</th>
                        <th>Submission</th>
                        <th>Files</th>
                        <th>Eval Score</th>
                        <th>Round 3 Status</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {listData.teams.map((team) => (
                        <tr key={team.teamId}>
                          <td>
                            <div style={{ fontWeight: 700 }}>{team.teamName}</div>
                            <div className="mono" style={{ fontSize: '0.78rem', color: 'var(--ink-secondary)' }}>
                              {team.teamRegistrationId}
                            </div>
                          </td>
                          <td>{team.collegeName}</td>
                          <td>
                            <div>{team.teamLeaderName}</div>
                            <div className="mono" style={{ fontSize: '0.76rem', color: 'var(--ink-muted)' }}>
                              {team.teamLeaderEmail}
                            </div>
                          </td>
                          <td>
                            <AppBadge
                              tone={
                                team.submissionStatus
                                  ? SUBMISSION_TONE[team.submissionStatus] ?? 'neutral'
                                  : 'neutral'
                              }
                            >
                              {team.submissionStatus ?? 'NOT_STARTED'}
                            </AppBadge>
                          </td>
                          <td className="mono">{team.uploadedFileCount}</td>
                          <td className="mono">
                            {team.evaluationScore !== null
                              ? `${team.evaluationScore.toFixed(2)} / 100`
                              : '--'}
                          </td>
                          <td>
                            <AppBadge
                              tone={
                                team.shortlistedForRound3
                                  ? 'success'
                                  : team.round2Status === 'REJECTED'
                                    ? 'danger'
                                    : 'gold'
                              }
                            >
                              {team.shortlistedForRound3
                                ? 'SHORTLISTED'
                                : team.round2Status === 'REJECTED'
                                  ? 'REJECTED'
                                  : 'PENDING'}
                            </AppBadge>
                          </td>
                          <td>
                            <AppButton
                              variant="secondary"
                              size="sm"
                              leftIcon={<Eye size={14} />}
                              onClick={() => setReviewTeamId(team.teamId)}
                            >
                              Review
                            </AppButton>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {listData.totalPages > 1 && (
                  <div
                    style={{
                      marginTop: '14px',
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                    }}
                  >
                    <span style={{ fontSize: '0.84rem', color: 'var(--ink-secondary)' }}>
                      Page {listData.page + 1} of {listData.totalPages} ({listData.filteredCount} teams)
                    </span>
                    <div className="admin-action-row">
                      <AppButton
                        variant="secondary"
                        size="sm"
                        disabled={page <= 0}
                        leftIcon={<ChevronLeft size={14} />}
                        onClick={() => setPage((p) => Math.max(0, p - 1))}
                      >
                        Previous
                      </AppButton>
                      <AppButton
                        variant="secondary"
                        size="sm"
                        disabled={page + 1 >= listData.totalPages}
                        leftIcon={<ChevronRight size={14} />}
                        onClick={() => setPage((p) => p + 1)}
                      >
                        Next
                      </AppButton>
                    </div>
                  </div>
                )}
              </>
            )}
          </AppCard>
        </div>
      )}

      {activeTab === 'policy' && (
        <AppCard variant="surface" accent="amber" padding="lg">
          <AppSectionHeader
            eyebrow="ADMIN UPLOAD POLICY"
            title="Round 2 File Upload Controls"
            subtitle={
              policy
                ? `Last updated ${formatDateTimeDisplay(policy.updatedAt)}. Changes take effect immediately for future uploads without deleting existing files.`
                : 'Configure file size, maximum count, allowed file extensions/MIME types, and upload permissions.'
            }
            headingAs="h3"
          />

          <form className="ds-form" style={{ marginTop: '16px' }} onSubmit={(e) => void handleSavePolicy(e)}>
            {policyError && (
              <AppAlert tone="danger" title="Policy Error" onDismiss={() => setPolicyError(null)}>
                {policyError}
              </AppAlert>
            )}
            {policyMessage && (
              <AppAlert tone="success" title="Policy Saved" onDismiss={() => setPolicyMessage(null)}>
                {policyMessage}
              </AppAlert>
            )}

            <div className="ds-form-grid-2">
              <AppInput
                name="maxSizeMb"
                type="number"
                label="Maximum Individual File Size (MB)"
                hint={`Currently ${formatBytesDisplay(Math.round((parseFloat(maxSizeMb) || 0) * 1024 * 1024))}`}
                value={maxSizeMb}
                onChange={(e) => setMaxSizeMb(e.target.value)}
                required
              />
              <AppInput
                name="maxFiles"
                type="number"
                label="Maximum Files Per Team Submission"
                hint="Admins can increase or decrease dynamically"
                value={maxFiles}
                onChange={(e) => setMaxFiles(e.target.value)}
                required
              />
            </div>

            <div className="ds-form-grid-2">
              <label className="ds-checkbox-card">
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={uploadsEnabled}
                  onChange={(e) => setUploadsEnabled(e.target.checked)}
                />
                <div>
                  <div className="ds-field-label">Enable New Uploads</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)' }}>
                    Allow shortlisted team leaders to upload Round 2 files.
                  </div>
                </div>
              </label>

              <label className="ds-checkbox-card">
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={allowFileRemoval}
                  onChange={(e) => setAllowFileRemoval(e.target.checked)}
                />
                <div>
                  <div className="ds-field-label">Allow File Removal Before Final Submit</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)' }}>
                    Allow team leaders to delete uploaded draft files before locking.
                  </div>
                </div>
              </label>

              <label className="ds-checkbox-card">
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={allowFileReplacement}
                  onChange={(e) => setAllowFileReplacement(e.target.checked)}
                />
                <div>
                  <div className="ds-field-label">Allow File Replacement Before Final Submit</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)' }}>
                    Allow team leaders to swap an uploaded file atomically.
                  </div>
                </div>
              </label>
            </div>

            <div>
              <div className="ds-field-label" style={{ marginBottom: '6px' }}>
                Quick-Add Engineering Format Presets
              </div>
              <div className="admin-action-row">
                {FORMAT_PRESETS.map((preset) => (
                  <AppButton
                    key={preset.ext}
                    type="button"
                    variant="secondary"
                    size="sm"
                    onClick={() => {
                      setExtensions((prev) =>
                        prev.includes(preset.ext) ? prev : [...prev, preset.ext]
                      );
                      setMimeTypes((prev) => {
                        const next = [...prev];
                        for (const m of preset.mimes) {
                          if (!next.includes(m)) next.push(m);
                        }
                        return next;
                      });
                    }}
                  >
                    + {preset.label}
                  </AppButton>
                ))}
              </div>
            </div>

            <div className="ds-form-grid-2">
              <div>
                <div className="ds-field-label" style={{ marginBottom: '6px' }}>
                  Allowed File Extensions ({extensions.length})
                </div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '8px' }}>
                  {extensions.map((ext) => (
                    <span key={ext} className="ds-badge ds-badge-blue" style={{ gap: '6px' }}>
                      .{ext}
                      <button
                        type="button"
                        aria-label={`Remove .${ext}`}
                        onClick={() => setExtensions((prev) => prev.filter((item) => item !== ext))}
                        style={{ background: 'none', border: 'none', color: 'inherit', cursor: 'pointer', padding: 0 }}
                      >
                        ×
                      </button>
                    </span>
                  ))}
                </div>
                <div style={{ display: 'flex', gap: '8px' }}>
                  <input
                    type="text"
                    className="ds-input"
                    placeholder="e.g. iges or stp"
                    value={newExtension}
                    onChange={(e) => setNewExtension(e.target.value)}
                  />
                  <AppButton
                    type="button"
                    variant="secondary"
                    size="sm"
                    leftIcon={<Plus size={14} />}
                    onClick={() => {
                      const clean = newExtension.trim().toLowerCase().replace(/^\.+/, '');
                      if (clean && !extensions.includes(clean)) {
                        setExtensions((prev) => [...prev, clean]);
                      }
                      setNewExtension('');
                    }}
                  >
                    Add
                  </AppButton>
                </div>
              </div>

              <div>
                <div className="ds-field-label" style={{ marginBottom: '6px' }}>
                  Allowed MIME Types ({mimeTypes.length})
                </div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '8px' }}>
                  {mimeTypes.map((mime) => (
                    <span key={mime} className="ds-badge ds-badge-neutral" style={{ gap: '6px' }}>
                      {mime}
                      <button
                        type="button"
                        aria-label={`Remove ${mime}`}
                        onClick={() => setMimeTypes((prev) => prev.filter((item) => item !== mime))}
                        style={{ background: 'none', border: 'none', color: 'inherit', cursor: 'pointer', padding: 0 }}
                      >
                        ×
                      </button>
                    </span>
                  ))}
                </div>
                <div style={{ display: 'flex', gap: '8px' }}>
                  <input
                    type="text"
                    className="ds-input"
                    placeholder="e.g. model/iges"
                    value={newMimeType}
                    onChange={(e) => setNewMimeType(e.target.value)}
                  />
                  <AppButton
                    type="button"
                    variant="secondary"
                    size="sm"
                    leftIcon={<Plus size={14} />}
                    onClick={() => {
                      const clean = newMimeType.trim().toLowerCase();
                      if (clean && !mimeTypes.includes(clean)) {
                        setMimeTypes((prev) => [...prev, clean]);
                      }
                      setNewMimeType('');
                    }}
                  >
                    Add
                  </AppButton>
                </div>
              </div>
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="templateName"
                label="Prescribed Submission Template Name (Optional)"
                placeholder="SIMULATHON 2027 Round 2 Submission Template.pptx"
                value={templateName}
                onChange={(e) => setTemplateName(e.target.value)}
              />
              <AppInput
                name="templateUrl"
                label="Prescribed Submission Template URL (Optional)"
                placeholder="https://..."
                value={templateUrl}
                onChange={(e) => setTemplateUrl(e.target.value)}
              />
            </div>

            <div>
              <AppButton
                type="submit"
                variant="primary"
                size="sm"
                loading={isSavingPolicy}
                leftIcon={<Save size={14} />}
              >
                Save Round 2 Upload Policy
              </AppButton>
            </div>
          </form>
        </AppCard>
      )}

      {activeTab === 'criteria' && (
        <AppCard variant="surface" accent="blue" padding="lg">
          <AppSectionHeader
            eyebrow={
              activeCriteria
                ? `ACTIVE VERSION #${activeCriteria.versionNumber}${
                    activeCriteria.proposedDefault ? ' · PROPOSED DEFAULT' : ''
                  }`
                : 'EVALUATION RUBRIC'
            }
            title="Round 2 Evaluation Criteria & Weightages"
            subtitle="Total criteria weight must equal 100.00%. Saving publishes a new criteria version while preserving historical evaluations."
            headingAs="h3"
            actions={
              <AppBadge tone={Math.abs(totalCriteriaWeight - 100) < 0.001 ? 'success' : 'danger'}>
                Total Weight: {totalCriteriaWeight.toFixed(2)}%
              </AppBadge>
            }
          />

          <form className="ds-form" style={{ marginTop: '16px' }} onSubmit={(e) => void handleSaveCriteria(e)}>
            {criteriaError && (
              <AppAlert tone="danger" title="Criteria Validation Error" onDismiss={() => setCriteriaError(null)}>
                {criteriaError}
              </AppAlert>
            )}
            {criteriaMessage && (
              <AppAlert tone="success" title="Criteria Version Published" onDismiss={() => setCriteriaMessage(null)}>
                {criteriaMessage}
              </AppAlert>
            )}

            <div className="admin-table-wrap">
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>Criterion Name</th>
                    <th>Description</th>
                    <th>Weight (%)</th>
                    <th>Max Score</th>
                    <th>Remove</th>
                  </tr>
                </thead>
                <tbody>
                  {criteriaRows.map((row, idx) => (
                    <tr key={idx}>
                      <td>
                        <input
                          type="text"
                          className="ds-input"
                          value={row.name}
                          maxLength={150}
                          required
                          onChange={(e) =>
                            setCriteriaRows((prev) =>
                              prev.map((r, i) => (i === idx ? { ...r, name: e.target.value } : r))
                            )
                          }
                        />
                      </td>
                      <td>
                        <input
                          type="text"
                          className="ds-input"
                          value={row.description}
                          maxLength={500}
                          onChange={(e) =>
                            setCriteriaRows((prev) =>
                              prev.map((r, i) =>
                                i === idx ? { ...r, description: e.target.value } : r
                              )
                            )
                          }
                        />
                      </td>
                      <td>
                        <input
                          type="number"
                          className="ds-input"
                          min={0.01}
                          max={100}
                          step={0.5}
                          style={{ width: '90px' }}
                          value={row.weightPercent}
                          onChange={(e) => {
                            const val = parseFloat(e.target.value);
                            setCriteriaRows((prev) =>
                              prev.map((r, i) =>
                                i === idx
                                  ? { ...r, weightPercent: Number.isFinite(val) ? val : 0 }
                                  : r
                              )
                            );
                          }}
                        />
                      </td>
                      <td>
                        <input
                          type="number"
                          className="ds-input"
                          min={0.01}
                          max={1000}
                          step={0.5}
                          style={{ width: '90px' }}
                          value={row.maxScore}
                          onChange={(e) => {
                            const val = parseFloat(e.target.value);
                            setCriteriaRows((prev) =>
                              prev.map((r, i) =>
                                i === idx ? { ...r, maxScore: Number.isFinite(val) ? val : 0 } : r
                              )
                            );
                          }}
                        />
                      </td>
                      <td>
                        <AppButton
                          type="button"
                          variant="danger"
                          size="sm"
                          disabled={criteriaRows.length <= 1}
                          leftIcon={<Trash2 size={13} />}
                          onClick={() =>
                            setCriteriaRows((prev) => prev.filter((_, i) => i !== idx))
                          }
                        >
                          Remove
                        </AppButton>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="admin-action-row">
              <AppButton
                type="button"
                variant="secondary"
                size="sm"
                leftIcon={<Plus size={14} />}
                onClick={() =>
                  setCriteriaRows((prev) => [
                    ...prev,
                    { name: '', description: '', weightPercent: 0, maxScore: 10 },
                  ])
                }
              >
                Add Criterion
              </AppButton>
            </div>

            <AppInput
              name="criteriaNotes"
              label="Rubric Version Notes (Optional)"
              value={criteriaNotes}
              onChange={(e) => setCriteriaNotes(e.target.value)}
            />

            <div>
              <AppButton
                type="submit"
                variant="primary"
                size="sm"
                loading={isSavingCriteria}
                disabled={isSavingCriteria || Math.abs(totalCriteriaWeight - 100) > 0.001}
                leftIcon={<Save size={14} />}
              >
                Save New Evaluation Criteria Version
              </AppButton>
            </div>

            {criteriaVersions.length > 0 && (
              <div style={{ marginTop: '8px', fontSize: '0.84rem', color: 'var(--ink-secondary)' }}>
                <strong>Saved Rubric Versions:</strong>{' '}
                {criteriaVersions
                  .map(
                    (v) =>
                      `v${v.versionNumber} (${v.active ? 'Active' : 'Archived'}${
                        v.proposedDefault ? ', Proposed Default' : ''
                      })`
                  )
                  .join(' · ')}
              </div>
            )}
          </form>
        </AppCard>
      )}

      <AdminRound2ReviewModal
        open={reviewTeamId !== null}
        teamId={reviewTeamId}
        onClose={() => setReviewTeamId(null)}
        onUpdated={() => void loadSubmissions()}
      />
    </div>
  );
};

export default AdminRound2Page;
