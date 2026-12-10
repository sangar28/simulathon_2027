import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Play, Trophy, Users } from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import {
  getParticipantShortlistStatus,
  listParticipantPhases,
  listParticipantQuizzes,
  ParticipantPhaseOverview,
  ParticipantQuizSummary,
  ParticipantShortlistStatus,
} from '../../services/participantPortalService';
import {
  getRound1ShortlistBadge,
  resolveEffectiveRound2Status,
} from '../../utils/shortlistStatus';

export const ParticipantOverviewPage: React.FC = () => {
  const { participant, claims, accessToken } = useAuth();

  const [quizzes, setQuizzes] = useState<ParticipantQuizSummary[]>([]);
  const [phases, setPhases] = useState<ParticipantPhaseOverview[]>([]);
  const [shortlistStatus, setShortlistStatus] = useState<ParticipantShortlistStatus | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [isLoadingStatus, setIsLoadingStatus] = useState(true);

  useEffect(() => {
    if (!accessToken) {
      setIsLoadingStatus(false);
      return;
    }

    const controller = new AbortController();
    setIsLoadingStatus(true);
    setStatusError(null);

    Promise.all([
      listParticipantQuizzes(accessToken, controller.signal).catch(() => [] as ParticipantQuizSummary[]),
      listParticipantPhases(accessToken, controller.signal).catch(() => [] as ParticipantPhaseOverview[]),
      getParticipantShortlistStatus(accessToken, controller.signal),
    ])
      .then(([quizList, phaseList, shortlist]) => {
        if (!controller.signal.aborted) {
          setQuizzes(quizList.filter((q) => q.phaseCode === 'ROUND_1'));
          setPhases(phaseList);
          setShortlistStatus(shortlist);
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setStatusError('Unable to load your latest competition and shortlist status. Please refresh and try again.');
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
  const resolvedShortlist = resolveEffectiveRound2Status(shortlistStatus, phases);
  const shortlistDecision = resolvedShortlist.decision;
  const shortlistBadge = getRound1ShortlistBadge(shortlistDecision);
  const effectiveIsLeader = shortlistStatus ? resolvedShortlist.isTeamLeader : activeRole === 'LEADER';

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
              ) : statusError ? (
                <AppAlert tone="warning" title="Status Unavailable">
                  {statusError}
                </AppAlert>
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

                  {shortlistDecision === 'SHORTLISTED' && (
                    <AppAlert tone="success" title="Advanced to Round 2 — Engineering Ideation & Design">
                      Congratulations! Your team has been officially shortlisted for Round 2.{' '}
                      {resolvedShortlist.round2Unlocked
                        ? effectiveIsLeader
                          ? 'You can now upload drafts, design files, and finalize your team submission.'
                          : 'Your Round 2 workspace is open in read-only mode. Only your registered Team Leader can upload or submit files.'
                        : 'Your Round 2 submission workspace will open automatically as soon as the organizing committee activates Round 2.'}
                    </AppAlert>
                  )}

                  {shortlistDecision === 'NOT_SHORTLISTED' && (
                    <AppAlert tone="warning" title="Not Shortlisted for Round 2">
                      Based on the official Round 1 evaluation and committee review, your team cannot
                      proceed to Round 2.
                    </AppAlert>
                  )}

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

                    {resolvedShortlist.round2Unlocked && (
                      <Link
                        to="/participant/rounds/round-2"
                        className="btn-primary btn-sm ds-btn ds-focusable"
                      >
                        <span>
                          {effectiveIsLeader ? 'Enter Round 2 Submission' : 'View Round 2 Workspace'}
                        </span>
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
