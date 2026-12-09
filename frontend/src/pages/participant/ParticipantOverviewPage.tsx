import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Play, Trophy, Users } from 'lucide-react';
import {
  AppBadge,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import {
  listParticipantPhases,
  listParticipantQuizzes,
  ParticipantPhaseOverview,
  ParticipantQuizSummary,
  ParticipantShortlistDecision,
} from '../../services/participantPortalService';

function getShortlistBadge(
  decision: ParticipantShortlistDecision
): { label: string; tone: AppBadgeTone } {
  if (decision === 'SHORTLISTED') {
    return { label: 'Shortlisted for Round 2', tone: 'success' };
  }
  if (decision === 'NOT_SHORTLISTED') {
    return { label: 'Not Shortlisted', tone: 'danger' };
  }
  return { label: 'Pending Review', tone: 'gold' };
}

export const ParticipantOverviewPage: React.FC = () => {
  const { participant, claims, accessToken } = useAuth();

  const [quizzes, setQuizzes] = useState<ParticipantQuizSummary[]>([]);
  const [phases, setPhases] = useState<ParticipantPhaseOverview[]>([]);
  const [isLoadingStatus, setIsLoadingStatus] = useState(true);

  useEffect(() => {
    if (!accessToken) {
      setIsLoadingStatus(false);
      return;
    }

    const controller = new AbortController();
    setIsLoadingStatus(true);

    Promise.all([
      listParticipantQuizzes(accessToken, controller.signal).catch(() => [] as ParticipantQuizSummary[]),
      listParticipantPhases(accessToken, controller.signal).catch(() => [] as ParticipantPhaseOverview[]),
    ])
      .then(([quizList, phaseList]) => {
        if (!controller.signal.aborted) {
          setQuizzes(quizList.filter((q) => q.phaseCode === 'ROUND_1'));
          setPhases(phaseList);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setIsLoadingStatus(false);
        }
      });

    return () => controller.abort();
  }, [accessToken]);

  const activeRole = claims?.role ?? participant?.role ?? 'MEMBER';
  const roleLabel = activeRole === 'LEADER' ? 'Team Leader' : 'Team Member';
  const teamRegistrationId = participant?.teamRegistrationId ?? claims?.teamRegistrationId ?? '—';
  const email = participant?.email ?? claims?.identifier ?? '—';

  const primaryQuiz = quizzes[0] ?? null;
  const round1Phase = phases.find((p) => p.phaseCode === 'ROUND_1');
  const round2Phase = phases.find((p) => p.phaseCode === 'ROUND_2');
  const shortlistDecision: ParticipantShortlistDecision =
    round2Phase?.shortlistDecision ?? round1Phase?.shortlistDecision ?? 'PENDING_REVIEW';
  const shortlistBadge = getShortlistBadge(shortlistDecision);

  return (
    <div className="portal-stack">
      <AppCard
        variant="surface"
        accent="blue"
        padding="lg"
        navyFooter={
          <>
            <span style={{ fontSize: '0.84rem', color: '#cbd5e1' }}>
              THIRAN 2027 · SIMULATHON Intercollege Engineering Competition
            </span>
            <span className="cad-card-footer-kicker">
              TEAM {teamRegistrationId}
            </span>
          </>
        }
      >
        <AppSectionHeader
          eyebrow="PARTICIPANT PORTAL"
          title={
            participant?.fullName
              ? `Welcome, ${participant.fullName}`
              : 'Welcome to SIMULATHON 2027'
          }
          subtitle="View your registered team details, attend Round 1 assessments, and track your team's official Round 2 shortlisting status."
          headingAs="h1"
          actions={
            <AppBadge tone={activeRole === 'LEADER' ? 'gold' : 'blue'} dot>
              {roleLabel}
            </AppBadge>
          }
        />

        <div className="portal-grid-2" style={{ marginTop: '24px' }}>
          <AppCard
            variant="panel"
            accent="amber"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="YOUR ACCOUNT"
                title="Participant & Team Summary"
                headingAs="h2"
              />
            }
          >
            <AppSpecTable
              rows={[
                { label: 'Team Registration ID', value: teamRegistrationId, mono: true },
                { label: 'Team Name', value: participant?.teamName ?? '—' },
                { label: 'College', value: participant?.collegeName ?? '—' },
                { label: 'Full Name', value: participant?.fullName ?? '—' },
                { label: 'Department', value: participant?.department ?? '—' },
                { label: 'Email', value: email, mono: true },
                { label: 'Role', value: roleLabel },
              ]}
            />
          </AppCard>

          <div className="portal-stack" style={{ gap: '20px' }}>
            <AppCard
              variant="panel"
              accent="magenta"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="COMPETITION PROGRESS"
                  title="Round 1 & Shortlisting Status"
                  subtitle="Live assessment availability and your team's official Round 2 decision."
                  headingAs="h2"
                  actions={<Trophy size={18} color="var(--event-magenta)" aria-hidden="true" />}
                />
              }
            >
              {isLoadingStatus ? (
                <div
                  role="status"
                  aria-live="polite"
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '8px',
                    color: 'var(--ink-secondary)',
                    fontSize: '0.88rem',
                  }}
                >
                  <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
                  <span>Loading competition status...</span>
                </div>
              ) : (
                <div className="portal-stack" style={{ gap: '14px' }}>
                  <AppSpecTable
                    rows={[
                      {
                        label: 'Round 1 Assessment',
                        value: primaryQuiz
                          ? primaryQuiz.title
                          : round1Phase
                            ? 'Not Yet Published'
                            : 'Schedule Pending',
                      },
                      {
                        label: 'Round 2 Shortlist Decision',
                        value: (
                          <AppBadge tone={shortlistBadge.tone} dot>
                            {shortlistBadge.label}
                          </AppBadge>
                        ),
                      },
                    ]}
                  />

                  <div className="admin-action-row">
                    {primaryQuiz && (primaryQuiz.activeAttemptId || primaryQuiz.canStartNewAttempt) && (
                      <Link
                        to={`/participant/rounds/quiz/${primaryQuiz.quizId}`}
                        className="btn-primary btn-sm ds-btn ds-focusable"
                      >
                        <Play size={14} />
                        <span>{primaryQuiz.activeAttemptId ? 'Resume Quiz' : 'Start Quiz'}</span>
                      </Link>
                    )}

                    {round2Phase?.round2Unlocked && (
                      <Link
                        to="/participant/rounds/round-2"
                        className="btn-primary btn-sm ds-btn ds-focusable"
                      >
                        <span>Enter Round 2</span>
                        <ArrowRight size={14} />
                      </Link>
                    )}

                    <Link to="/participant/rounds" className="inline-link ds-focusable">
                      <span>View Competition Rounds</span>
                      <ArrowRight size={15} />
                    </Link>
                  </div>
                </div>
              )}
            </AppCard>

            <AppCard
              variant="panel"
              accent="blue"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="TEAM"
                  title="Team Details"
                  subtitle="Review your team registration summary and member information."
                  headingAs="h2"
                  actions={<Users size={18} color="var(--brand-blue)" aria-hidden="true" />}
                />
              }
            >
              <Link to="/participant/team" className="inline-link ds-focusable">
                <span>View Team Page</span>
                <ArrowRight size={15} />
              </Link>
            </AppCard>
          </div>
        </div>
      </AppCard>
    </div>
  );
};

export default ParticipantOverviewPage;
