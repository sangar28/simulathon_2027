import React, { useCallback, useEffect, useState } from 'react';
import { Edit3, RefreshCw } from 'lucide-react';
import { PhaseEditModal } from '../../components/admin/PhaseEditModal';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone, AppSpecRow } from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { listAdminPhases } from '../../services/adminPhaseService';
import { ApiClientError } from '../../services/apiClient';
import type { CompetitionPhase, PhaseCode, PhaseStatus } from '../../types/admin';
import {
  formatDateDisplay,
  formatDateTimeDisplay,
  formatTimeDisplay,
} from '../../utils/adminDateTime';

const REQUIRED_PHASE_TEMPLATES: Record<
  PhaseCode,
  { displayOrder: number; title: string; description: string }
> = {
  ROUND_1: {
    displayOrder: 1,
    title: 'Round 1 — Engineering Olympiad',
    description:
      'Online individual MCQ engineering assessment covering engineering fundamentals and analytical reasoning.',
  },
  ROUND_2: {
    displayOrder: 2,
    title: 'Round 2 — Engineering Ideation & Design',
    description:
      'Shortlisted teams submit their engineering idea, problem analysis, sketches, drawings, CAD representations, working principle, materials, feasibility, and expected performance.',
  },
  ROUND_3: {
    displayOrder: 3,
    title: 'Round 3 — Simulation & Hardware Challenge',
    description:
      'Final offline competition at Sri Eshwar College of Engineering, Coimbatore.',
  },
};

function buildMissingPhasePlaceholder(phaseCode: PhaseCode): CompetitionPhase {
  const template = REQUIRED_PHASE_TEMPLATES[phaseCode];
  const now = new Date().toISOString();
  return {
    id: `uninitialized-${phaseCode}`,
    phaseCode,
    displayOrder: template.displayOrder,
    title: template.title,
    description: template.description,
    instructions: null,
    timezone: 'Asia/Kolkata',
    startAt: null,
    endAt: null,
    status: 'DRAFT',
    enabled: false,
    problemStatementTitle: null,
    problemStatementContent: null,
    problemStatementPublishedAt: null,
    submissionOpenAt: null,
    submissionDeadlineAt: null,
    eventDate: null,
    reportingTime: null,
    eventStartTime: null,
    eventEndTime: null,
    venue: null,
    createdAt: now,
    updatedAt: now,
  };
}

const STATUS_BADGE_TONE: Record<PhaseStatus, AppBadgeTone> = {
  DRAFT: 'neutral',
  SCHEDULED: 'gold',
  OPEN: 'success',
  CLOSED: 'danger',
};

function buildPhaseSpecRows(phase: CompetitionPhase): AppSpecRow[] {
  const rows: AppSpecRow[] = [
    {
      label: 'Phase Start',
      value: formatDateTimeDisplay(phase.startAt, 'Not scheduled'),
      mono: Boolean(phase.startAt),
    },
    {
      label: 'Phase End',
      value: formatDateTimeDisplay(phase.endAt, 'Not scheduled'),
      mono: Boolean(phase.endAt),
    },
    {
      label: 'Timezone',
      value: phase.timezone,
      mono: true,
    },
  ];

  if (phase.problemStatementTitle || phase.problemStatementPublishedAt) {
    rows.push({
      label: 'Problem Statement',
      value: phase.problemStatementTitle
        ? `${phase.problemStatementTitle}${
            phase.problemStatementPublishedAt
              ? ` (Published ${formatDateTimeDisplay(phase.problemStatementPublishedAt)})`
              : ''
          }`
        : `Published ${formatDateTimeDisplay(phase.problemStatementPublishedAt)}`,
    });
  }

  if (phase.submissionOpenAt || phase.submissionDeadlineAt) {
    rows.push({
      label: 'Submission Window',
      value: `${formatDateTimeDisplay(phase.submissionOpenAt, 'Unset')} → ${formatDateTimeDisplay(
        phase.submissionDeadlineAt,
        'Unset'
      )}`,
      mono: true,
    });
  }

  if (phase.eventDate || phase.venue || phase.reportingTime || phase.eventStartTime) {
    const timeSummary =
      phase.eventStartTime || phase.eventEndTime
        ? `${formatTimeDisplay(phase.eventStartTime, '?')} – ${formatTimeDisplay(
            phase.eventEndTime,
            '?'
          )}`
        : null;
    const parts = [
      phase.eventDate ? formatDateDisplay(phase.eventDate) : null,
      phase.reportingTime ? `Report ${formatTimeDisplay(phase.reportingTime)}` : null,
      timeSummary,
      phase.venue,
    ].filter(Boolean);

    rows.push({
      label: 'Offline Event',
      value: parts.join(' · '),
    });
  }

  rows.push({
    label: 'Last Updated',
    value: formatDateTimeDisplay(phase.updatedAt),
    mono: true,
  });

  return rows;
}

export const AdminPhasesPage: React.FC = () => {
  const { accessToken } = useAdminAuth();

  const [phases, setPhases] = useState<CompetitionPhase[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [editingPhase, setEditingPhase] = useState<CompetitionPhase | null>(null);

  const loadPhases = useCallback(
    async (options: { backgroundRefresh?: boolean; signal?: AbortSignal } = {}) => {
      if (!accessToken) {
        setIsLoading(false);
        setIsRefreshing(false);
        return;
      }

      if (options.backgroundRefresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setLoadError(null);

      try {
        const result = await listAdminPhases(accessToken, options.signal);
        setPhases(result);
      } catch (err) {
        if (options.signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        setLoadError(
          err instanceof ApiClientError
            ? err.message
            : 'Failed to load competition phases from the backend.'
        );
      } finally {
        if (!options.signal?.aborted) {
          setIsLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [accessToken]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadPhases({ signal: controller.signal });
    return () => controller.abort();
  }, [loadPhases]);

  const handlePhaseSaved = async (updated: CompetitionPhase) => {
    setEditingPhase(null);
    setSuccessMessage(
      `${updated.phaseCode} ("${updated.title}") saved — status ${updated.status}, ${
        updated.enabled ? 'enabled' : 'disabled'
      }.`
    );
    await loadPhases({ backgroundRefresh: true });
  };

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="COMPETITION LIFECYCLE"
          title="Competition Phase Management"
          subtitle="Configure availability windows, status, instructions, and round metadata across Round 1, Round 2, and Round 3."
          headingAs="h2"
          actions={
            <AppButton
              variant="secondary"
              size="sm"
              loading={isRefreshing}
              disabled={isLoading || isRefreshing}
              leftIcon={<RefreshCw size={14} />}
              onClick={() => void loadPhases({ backgroundRefresh: true })}
            >
              {isRefreshing ? 'Refreshing...' : 'Refresh Phases'}
            </AppButton>
          }
        />

        {successMessage && (
          <div style={{ marginTop: '20px' }}>
            <AppAlert
              tone="success"
              title="Phase updated"
              onDismiss={() => setSuccessMessage(null)}
            >
              {successMessage}
            </AppAlert>
          </div>
        )}

        {loadError && (
          <div style={{ marginTop: '20px' }}>
            <AppAlert tone="danger" title="Failed to load phases">
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: '12px',
                  flexWrap: 'wrap',
                }}
              >
                <span>{loadError}</span>
                <AppButton
                  variant="secondary"
                  size="sm"
                  onClick={() => void loadPhases()}
                >
                  Retry
                </AppButton>
              </div>
            </AppAlert>
          </div>
        )}
      </AppCard>

      {isLoading && (
        <AppCard variant="surface" accent="blue" padding="lg">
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
            <span>Loading competition phases from /api/v1/admin/phases...</span>
          </div>
        </AppCard>
      )}

      {!isLoading && !loadError && (() => {
        const missingCodes = (['ROUND_1', 'ROUND_2', 'ROUND_3'] as PhaseCode[]).filter(
          (code) => !phases.some((p) => p.phaseCode === code)
        );
        if (missingCodes.length === 0) return null;
        return (
          <AppCard variant="surface" accent="amber" padding="lg">
            <AppSectionHeader
              eyebrow="MISSING PHASE RECORDS"
              title="Initialize Unconfigured Competition Phases"
              subtitle="Shortlisting and submissions require target competition phases to exist. Configure any missing phase below."
              headingAs="h3"
            />
            <div className="admin-action-row" style={{ marginTop: '14px' }}>
              {missingCodes.map((code) => (
                <AppButton
                  key={code}
                  variant="primary"
                  size="sm"
                  onClick={() => {
                    setSuccessMessage(null);
                    setEditingPhase(buildMissingPhasePlaceholder(code));
                  }}
                >
                  Configure {code}
                </AppButton>
              ))}
            </div>
          </AppCard>
        );
      })()}

      {!isLoading && phases.length > 0 && (
        <div className="portal-stack">
          {phases.map((phase) => (
            <AppCard
              key={phase.id}
              variant="surface"
              accent={phase.status === 'OPEN' && phase.enabled ? 'blue' : 'amber'}
              padding="lg"
            >
              <div className="admin-phase-header">
                <div style={{ minWidth: 0, flex: '1 1 320px' }}>
                  <div className="admin-phase-badges">
                    <AppBadge tone="blue" dot>
                      {phase.phaseCode}
                    </AppBadge>
                    <AppBadge tone="neutral">ORDER #{phase.displayOrder}</AppBadge>
                    <AppBadge tone={STATUS_BADGE_TONE[phase.status]} dot>
                      {phase.status}
                    </AppBadge>
                    <AppBadge tone={phase.enabled ? 'success' : 'danger'}>
                      {phase.enabled ? 'ENABLED' : 'DISABLED'}
                    </AppBadge>
                  </div>

                  <h3 className="admin-phase-title">{phase.title}</h3>
                  {phase.description && (
                    <p className="admin-phase-description">{phase.description}</p>
                  )}
                </div>

                <AppButton
                  variant="primary"
                  size="sm"
                  leftIcon={<Edit3 size={14} />}
                  onClick={() => {
                    setSuccessMessage(null);
                    setEditingPhase(phase);
                  }}
                >
                  Edit Phase
                </AppButton>
              </div>

              {phase.instructions && (
                <div className="admin-phase-instructions">
                  <span className="admin-phase-instructions-label">Participant Instructions</span>
                  <div style={{ whiteSpace: 'pre-wrap' }}>{phase.instructions}</div>
                </div>
              )}

              <div style={{ marginTop: '18px' }}>
                <AppSpecTable rows={buildPhaseSpecRows(phase)} />
              </div>
            </AppCard>
          ))}
        </div>
      )}

      <PhaseEditModal
        open={editingPhase !== null}
        phase={editingPhase}
        onClose={() => setEditingPhase(null)}
        onSaved={(updated) => void handlePhaseSaved(updated)}
      />
    </div>
  );
};

export default AdminPhasesPage;
