import React, { useCallback, useEffect, useState } from 'react';
import { Award, Users } from 'lucide-react';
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
import { getAdminTeamDetail } from '../../services/adminTeamMonitoringService';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminTeamDetailResponse,
  TeamPhaseEligibilityStatus,
} from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

export interface TeamDetailModalProps {
  open: boolean;
  teamId: string | null;
  onClose: () => void;
}

const ELIGIBILITY_TONE: Record<TeamPhaseEligibilityStatus, AppBadgeTone> = {
  NOT_ELIGIBLE: 'neutral',
  ELIGIBLE: 'blue',
  IN_PROGRESS: 'gold',
  SUBMITTED: 'blue',
  SHORTLISTED: 'success',
  REJECTED: 'danger',
  FINALIST: 'magenta',
  WINNER: 'gold',
};

export const TeamDetailModal: React.FC<TeamDetailModalProps> = ({
  open,
  teamId,
  onClose,
}) => {
  const { accessToken } = useAdminAuth();

  const [detail, setDetail] = useState<AdminTeamDetailResponse | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadDetail = useCallback(
    async (signal?: AbortSignal) => {
      if (!open || !teamId || !accessToken) return;
      setIsLoading(true);
      setError(null);
      try {
        const result = await getAdminTeamDetail(teamId, accessToken, signal);
        setDetail(result);
      } catch (err) {
        if (signal?.aborted) return;
        setError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to load team details. Please try again.'
        );
      } finally {
        if (!signal?.aborted) {
          setIsLoading(false);
        }
      }
    },
    [open, teamId, accessToken]
  );

  useEffect(() => {
    if (!open || !teamId) {
      setDetail(null);
      setError(null);
      return;
    }
    const controller = new AbortController();
    void loadDetail(controller.signal);
    return () => controller.abort();
  }, [open, teamId, loadDetail]);

  return (
    <AppModal
      open={open}
      onClose={onClose}
      maxWidth={820}
      eyebrow={detail?.teamRegistrationId ?? 'TEAM DETAILS'}
      title={detail?.teamName ?? 'Registered Team Details'}
      footer={
        <AppButton variant="secondary" onClick={onClose}>
          Close
        </AppButton>
      }
    >
      <div className="ds-form">
        {isLoading && (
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
            <span>Loading registered team roster...</span>
          </div>
        )}

        {!isLoading && error && (
          <AppAlert tone="danger" title="Unable to load team">
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '12px',
                flexWrap: 'wrap',
              }}
            >
              <span>{error}</span>
              <AppButton variant="secondary" size="sm" onClick={() => void loadDetail()}>
                Retry
              </AppButton>
            </div>
          </AppAlert>
        )}

        {!isLoading && !error && detail && (
          <div className="portal-stack" style={{ gap: '18px' }}>
            <AppCard variant="panel" accent="blue" padding="md">
              <AppSpecTable
                rows={[
                  {
                    label: 'Team Registration ID',
                    value: detail.teamRegistrationId,
                    mono: true,
                  },
                  { label: 'Team Name', value: detail.teamName },
                  { label: 'College Name', value: detail.collegeName },
                  {
                    label: 'Team Leader',
                    value: detail.leader
                      ? `${detail.leader.fullName} (${detail.leader.email})`
                      : 'Not recorded',
                  },
                  {
                    label: 'Total Members',
                    value: `${detail.memberCount} registered participant(s)`,
                    mono: true,
                  },
                  {
                    label: 'Registered At',
                    value: formatDateTimeDisplay(detail.registeredAt),
                    mono: true,
                  },
                ]}
              />
            </AppCard>

            <AppCard
              variant="panel"
              accent="amber"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="COMPLETE ROSTER"
                  title={`Team Members (${detail.members.length})`}
                  headingAs="h3"
                  actions={<Users size={16} color="var(--brand-blue)" aria-hidden="true" />}
                />
              }
            >
              {detail.members.length === 0 ? (
                <p style={{ margin: 0, fontSize: '0.88rem', color: 'var(--ink-secondary)' }}>
                  No participant accounts recorded for this team.
                </p>
              ) : (
                <div className="ds-table-wrap">
                  <table className="ds-table">
                    <thead>
                      <tr>
                        <th>Name</th>
                        <th>Role</th>
                        <th>Department</th>
                        <th>Email</th>
                        <th>Phone</th>
                      </tr>
                    </thead>
                    <tbody>
                      {detail.members.map((member) => (
                        <tr key={member.participantId}>
                          <td style={{ fontWeight: 600 }}>{member.fullName}</td>
                          <td>
                            <AppBadge tone={member.role === 'LEADER' ? 'gold' : 'blue'}>
                              {member.role === 'LEADER' ? 'Team Leader' : 'Member'}
                            </AppBadge>
                          </td>
                          <td>{member.department}</td>
                          <td className="mono">{member.email}</td>
                          <td className="mono">{member.phone}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </AppCard>

            <AppCard
              variant="panel"
              accent="magenta"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="COMPETITION PROGRESS"
                  title="Phase & Shortlisting Status"
                  headingAs="h3"
                  actions={<Award size={16} color="var(--event-magenta)" aria-hidden="true" />}
                />
              }
            >
              {detail.phaseStatuses.length === 0 ? (
                <p style={{ margin: 0, fontSize: '0.88rem', color: 'var(--ink-secondary)' }}>
                  No round-specific evaluation or shortlist records exist for this team yet.
                </p>
              ) : (
                <div className="ds-table-wrap">
                  <table className="ds-table">
                    <thead>
                      <tr>
                        <th>Phase</th>
                        <th>Status</th>
                        <th>Shortlisted</th>
                        <th>Score</th>
                        <th>Remarks</th>
                      </tr>
                    </thead>
                    <tbody>
                      {detail.phaseStatuses.map((phaseStatus) => (
                        <tr key={phaseStatus.phaseCode}>
                          <td>
                            <div className="mono" style={{ fontWeight: 600 }}>
                              {phaseStatus.phaseCode}
                            </div>
                            <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                              {phaseStatus.phaseTitle}
                            </div>
                          </td>
                          <td>
                            <AppBadge tone={ELIGIBILITY_TONE[phaseStatus.eligibilityStatus]} dot>
                              {phaseStatus.eligibilityStatus}
                            </AppBadge>
                          </td>
                          <td>
                            <AppBadge tone={phaseStatus.shortlistedForNextRound ? 'success' : 'neutral'}>
                              {phaseStatus.shortlistedForNextRound ? 'YES' : 'NO'}
                            </AppBadge>
                          </td>
                          <td className="mono">
                            {phaseStatus.evaluationScore !== null
                              ? phaseStatus.evaluationScore
                              : '—'}
                          </td>
                          <td>{phaseStatus.adminRemarks ?? '—'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </AppCard>
          </div>
        )}
      </div>
    </AppModal>
  );
};

export default TeamDetailModal;
