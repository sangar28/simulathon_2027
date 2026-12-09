import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Calendar, CheckCircle2, Lock, RefreshCw } from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { ApiClientError } from '../../services/apiClient';
import {
  getParticipantPhaseAccess,
  ParticipantPhaseAccess,
} from '../../services/participantPortalService';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

export const ParticipantRound2Page: React.FC = () => {
  const { accessToken } = useAuth();

  const [phaseAccess, setPhaseAccess] = useState<ParticipantPhaseAccess | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [deniedMessage, setDeniedMessage] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  const loadRound2Access = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken) {
        setIsLoading(false);
        return;
      }

      setIsLoading(true);
      setDeniedMessage(null);
      setLoadError(null);

      try {
        const response = await getParticipantPhaseAccess('ROUND_2', accessToken, signal);
        setPhaseAccess(response);
      } catch (err) {
        if (signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        if (err instanceof ApiClientError && (err.status === 403 || err.status === 404)) {
          setDeniedMessage(
            err.status === 403
              ? 'Round 2 — Engineering Ideation & Design is restricted to teams manually shortlisted from Round 1.'
              : 'Round 2 workspace is not open or published yet.'
          );
          setPhaseAccess(null);
        } else {
          setLoadError('Unable to verify Round 2 eligibility right now. Please try again.');
        }
      } finally {
        if (!signal?.aborted) {
          setIsLoading(false);
        }
      }
    },
    [accessToken]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadRound2Access(controller.signal);
    return () => controller.abort();
  }, [loadRound2Access]);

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
          <span>Verifying Round 2 eligibility...</span>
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
            leftIcon={<RefreshCw size={14} />}
            onClick={() => void loadRound2Access()}
          >
            Refresh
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
        ) : loadError || !phaseAccess ? (
          <AppAlert tone="danger" title="Round 2 Status Unavailable">
            {loadError ?? 'Unable to load Round 2 information.'}
          </AppAlert>
        ) : (
          <div className="portal-stack" style={{ gap: '22px' }}>
            <AppSectionHeader
              eyebrow="STAGE 02 · SHORTLISTED TEAM WORKSPACE"
              title={phaseAccess.title}
              subtitle={phaseAccess.description ?? undefined}
              headingAs="h1"
              actions={
                <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                  <AppBadge tone="success" dot icon={<CheckCircle2 size={12} />}>
                    Shortlisted · Eligible
                  </AppBadge>
                  <AppBadge tone={phaseAccess.status === 'OPEN' ? 'blue' : 'gold'}>
                    {phaseAccess.status}
                  </AppBadge>
                </div>
              }
            />

            <AppSpecTable
              rows={[
                { label: 'Team Shortlist Decision', value: 'Shortlisted for Round 2' },
                {
                  label: 'Decision Recorded',
                  value: phaseAccess.decidedAt
                    ? formatDateTimeDisplay(phaseAccess.decidedAt)
                    : 'Confirmed',
                },
                {
                  label: 'Submission Open',
                  value: phaseAccess.submissionOpenAt
                    ? formatDateTimeDisplay(phaseAccess.submissionOpenAt)
                    : 'Schedule pending',
                },
                {
                  label: 'Submission Deadline',
                  value: phaseAccess.submissionDeadlineAt
                    ? formatDateTimeDisplay(phaseAccess.submissionDeadlineAt)
                    : 'Schedule pending',
                },
                { label: 'Official Timezone', value: phaseAccess.timezone },
              ]}
            />

            {phaseAccess.instructions && (
              <AppCard
                variant="panel"
                accent="blue"
                padding="md"
                header={
                  <AppSectionHeader
                    eyebrow="GUIDELINES"
                    title="Round 2 Instructions"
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
                  {phaseAccess.instructions}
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
                  title={phaseAccess.problemStatementTitle ?? 'Round 2 Problem Statement'}
                  headingAs="h2"
                  actions={<Calendar size={17} color="var(--event-amber)" aria-hidden="true" />}
                />
              }
            >
              {phaseAccess.problemStatementContent ? (
                <p
                  style={{
                    margin: 0,
                    fontSize: '0.94rem',
                    lineHeight: 1.7,
                    color: 'var(--ink-primary)',
                    whiteSpace: 'pre-wrap',
                  }}
                >
                  {phaseAccess.problemStatementContent}
                </p>
              ) : (
                <AppAlert tone="info" title="Problem Statement Pending Publication">
                  Your team is officially shortlisted for Round 2. The official Round 2 problem
                  statement will appear here as soon as it is published by the organizing committee.
                </AppAlert>
              )}
            </AppCard>
          </div>
        )}
      </AppCard>
    </div>
  );
};

export default ParticipantRound2Page;
