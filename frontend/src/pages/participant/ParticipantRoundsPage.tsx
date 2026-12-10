import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowLeft,
  ArrowRight,
  Calendar,
  CheckCircle2,
  Clock,
  Play,
  RefreshCw,
  Trophy,
} from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { ApiClientError } from '../../services/apiClient';
import {
  getParticipantShortlistStatus,
  listParticipantPhases,
  listParticipantQuizzes,
  ParticipantPhaseOverview,
  ParticipantQuizSummary,
  ParticipantShortlistDecision,
  ParticipantShortlistStatus,
} from '../../services/participantPortalService';
import {
  resolveEffectiveRound2Status,
} from '../../utils/shortlistStatus';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

function getQuizStateBadge(quiz: ParticipantQuizSummary): { label: string; tone: AppBadgeTone } {
  const serverMs = new Date(quiz.serverTime).getTime();
  const openMs = new Date(quiz.openAt).getTime();
  const closeMs = new Date(quiz.closeAt).getTime();

  if (!quiz.eligible) {
    return { label: 'Not Eligible', tone: 'danger' };
  }
  if (quiz.activeAttemptId) {
    return { label: 'In Progress', tone: 'gold' };
  }
  if (quiz.attemptsUsed > 0 && quiz.attemptsUsed >= quiz.maxAttempts) {
    return { label: 'Submitted', tone: 'blue' };
  }
  if (quiz.status === 'SCHEDULED' || serverMs < openMs) {
    return { label: 'Upcoming', tone: 'gold' };
  }
  if (quiz.status === 'OPEN' && serverMs >= openMs && serverMs < closeMs) {
    return { label: 'Available', tone: 'success' };
  }
  return { label: 'Closed', tone: 'danger' };
}

function getShortlistBadge(
  decision: ParticipantShortlistDecision,
  round2Unlocked: boolean
): { label: string; tone: AppBadgeTone } {
  if (decision === 'SHORTLISTED') {
    return {
      label: round2Unlocked ? 'SHORTLISTED FOR ROUND 2 · WORKSPACE OPEN' : 'SHORTLISTED FOR ROUND 2',
      tone: 'success',
    };
  }
  if (decision === 'NOT_SHORTLISTED') {
    return { label: 'NOT SHORTLISTED FOR ROUND 2', tone: 'danger' };
  }
  return { label: 'PENDING REVIEW', tone: 'gold' };
}

function formatRoundHeading(
  roundNumber: 1 | 2 | 3,
  phaseTitle: string | null | undefined,
  fallbackTitle: string
): string {
  const trimmed = phaseTitle?.trim();
  if (!trimmed) {
    return fallbackTitle;
  }
  const duplicatePrefixPattern = new RegExp(`^round\\s*${roundNumber}\\s*(?:[-—–:]\\s*)?`, 'i');
  if (duplicatePrefixPattern.test(trimmed)) {
    const remainder = trimmed.replace(duplicatePrefixPattern, '').trim();
    return remainder ? `Round ${roundNumber} — ${remainder}` : fallbackTitle;
  }
  return `Round ${roundNumber} — ${trimmed}`;
}

function getPhaseHeaderBadge(
  phase: ParticipantPhaseOverview | undefined
): { label: string; tone: AppBadgeTone } {
  if (!phase || !phase.enabled || phase.status === 'DRAFT') {
    return { label: 'Schedule Pending', tone: 'gold' };
  }
  if (phase.status === 'OPEN') {
    return { label: 'Phase Open', tone: 'blue' };
  }
  if (phase.status === 'SCHEDULED') {
    return { label: 'Phase Scheduled', tone: 'gold' };
  }
  return { label: 'Phase Closed', tone: 'neutral' };
}

export const ParticipantRoundsPage: React.FC = () => {
  const { accessToken } = useAuth();

  const [round1Quizzes, setRound1Quizzes] = useState<ParticipantQuizSummary[]>([]);
  const [phases, setPhases] = useState<ParticipantPhaseOverview[]>([]);
  const [shortlistStatus, setShortlistStatus] = useState<ParticipantShortlistStatus | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  const loadRounds = useCallback(
    async (options: { refresh?: boolean; signal?: AbortSignal } = {}) => {
      if (!accessToken) {
        setIsLoading(false);
        setIsRefreshing(false);
        return;
      }

      if (options.refresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setLoadError(null);

      try {
        const [quizzes, phaseOverviews, shortlist] = await Promise.all([
          listParticipantQuizzes(accessToken, options.signal),
          listParticipantPhases(accessToken, options.signal),
          getParticipantShortlistStatus(accessToken, options.signal),
        ]);
        setRound1Quizzes(quizzes.filter((q) => q.phaseCode === 'ROUND_1'));
        setPhases(phaseOverviews);
        setShortlistStatus(shortlist);
      } catch (err) {
        if (options.signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        if (import.meta.env.DEV) {
          console.error(
            'Unable to fetch participant rounds',
            err instanceof ApiClientError ? { status: err.status } : err
          );
        }
        setLoadError('Unable to load round availability right now. Please try again.');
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
    void loadRounds({ signal: controller.signal });
    return () => controller.abort();
  }, [loadRounds]);

  const round1Phase = phases.find((p) => p.phaseCode === 'ROUND_1');
  const round2Phase = phases.find((p) => p.phaseCode === 'ROUND_2');
  const round3Phase = phases.find((p) => p.phaseCode === 'ROUND_3');

  const resolvedShortlist = resolveEffectiveRound2Status(shortlistStatus, phases);
  const effectiveRound2Decision: ParticipantShortlistDecision = resolvedShortlist.decision;
  const round2Unlocked = resolvedShortlist.round2Unlocked;
  const isRound2TeamLeader = shortlistStatus ? resolvedShortlist.isTeamLeader : false;
  const effectiveRound2DecidedAt = shortlistStatus?.decidedAt ?? round2Phase?.decidedAt ?? null;
  const round2Badge = getShortlistBadge(effectiveRound2Decision, round2Unlocked);

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="COMPETITION STRUCTURE"
          title="Competition Rounds"
          subtitle="Track the three stages of THIRAN 2027 SIMULATHON, round schedules, Round 1 assessments, and your team's official shortlisting decisions."
          headingAs="h1"
          actions={
            <AppButton
              variant="secondary"
              size="sm"
              loading={isRefreshing}
              disabled={isLoading || isRefreshing}
              leftIcon={<RefreshCw size={14} />}
              onClick={() => void loadRounds({ refresh: true })}
            >
              {isRefreshing ? 'Refreshing...' : 'Refresh Status'}
            </AppButton>
          }
        />

        {loadError && (
          <div style={{ marginTop: '20px' }}>
            <AppAlert tone="danger" title="Round Status Unavailable">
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
                <AppButton variant="secondary" size="sm" onClick={() => void loadRounds()}>
                  Retry
                </AppButton>
              </div>
            </AppAlert>
          </div>
        )}
      </AppCard>

      {/* Round 1 — Engineering Olympiad */}
      <AppCard
        variant="surface"
        accent="blue"
        padding="lg"
        header={
          <AppSectionHeader
            eyebrow="STAGE 01 · PRELIMINARY ASSESSMENT"
            title={formatRoundHeading(1, round1Phase?.title, 'Round 1 — Engineering Olympiad')}
            subtitle={round1Phase?.description ?? 'Online individual MCQ engineering assessment.'}
            headingAs="h2"
            actions={
              isLoading ? (
                <AppBadge tone="neutral">Checking Status</AppBadge>
              ) : round1Quizzes.length > 0 ? (
                <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                  <AppBadge tone={getQuizStateBadge(round1Quizzes[0]).tone} dot>
                    {getQuizStateBadge(round1Quizzes[0]).label}
                  </AppBadge>
                  <AppBadge tone={round1Quizzes[0].eligible ? 'success' : 'danger'}>
                    {round1Quizzes[0].eligible ? 'Team Eligible' : 'Not Eligible'}
                  </AppBadge>
                </div>
              ) : (
                <AppBadge tone={getPhaseHeaderBadge(round1Phase).tone}>
                  {getPhaseHeaderBadge(round1Phase).label}
                </AppBadge>
              )
            }
          />
        }
      >
        {isLoading ? (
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
            <span>Checking Round 1 assessment availability...</span>
          </div>
        ) : round1Quizzes.length === 0 ? (
          <div className="portal-stack" style={{ gap: '14px' }}>
            {round1Phase && (round1Phase.startAt || round1Phase.endAt) && (
              <AppSpecTable
                rows={[
                  { label: 'Phase Status', value: round1Phase.status },
                  {
                    label: 'Phase Window',
                    value: `${
                      round1Phase.startAt ? formatDateTimeDisplay(round1Phase.startAt) : 'Not set'
                    } – ${round1Phase.endAt ? formatDateTimeDisplay(round1Phase.endAt) : 'Not set'}`,
                  },
                  { label: 'Official Timezone', value: round1Phase.timezone },
                ]}
              />
            )}
            <AppAlert tone="info" title="Assessment Schedule Will Be Available Here">
              No Round 1 assessment is currently open or published for your portal. Details and your
              team&apos;s eligibility status will appear here once Round 1 is scheduled and published.
            </AppAlert>
          </div>
        ) : (
          <div className="portal-stack" style={{ gap: '18px' }}>
            {round1Quizzes.map((quiz) => {
              const stateBadge = getQuizStateBadge(quiz);
              const hasCompletedOrUsed = quiz.attemptsUsed > 0 && !quiz.activeAttemptId;
              return (
                <AppCard key={quiz.quizId} variant="panel" accent="amber" padding="md">
                  <div
                    style={{
                      display: 'flex',
                      flexWrap: 'wrap',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: '12px',
                      marginBottom: '14px',
                    }}
                  >
                    <div>
                      <h3
                        style={{
                          margin: 0,
                          fontFamily: 'var(--font-display)',
                          fontSize: '1.08rem',
                          color: 'var(--ink-primary)',
                        }}
                      >
                        {quiz.title}
                      </h3>
                      {quiz.description && (
                        <p
                          style={{
                            margin: '4px 0 0',
                            fontSize: '0.88rem',
                            color: 'var(--ink-secondary)',
                          }}
                        >
                          {quiz.description}
                        </p>
                      )}
                    </div>

                    <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                      <AppBadge tone={stateBadge.tone} dot>
                        {stateBadge.label}
                      </AppBadge>
                      <AppBadge tone={quiz.eligible ? 'success' : 'danger'}>
                        {quiz.eligible ? 'Eligible' : 'Not Eligible'}
                      </AppBadge>
                    </div>
                  </div>

                  <AppSpecTable
                    rows={[
                      {
                        label: 'Assessment Window',
                        value: `${formatDateTimeDisplay(quiz.openAt)} – ${formatDateTimeDisplay(
                          quiz.closeAt
                        )}`,
                      },
                      {
                        label: 'Duration',
                        value: `${quiz.durationMinutes} minutes`,
                      },
                      {
                        label: 'Questions & Total Marks',
                        value: `${quiz.questionCount} questions · ${quiz.totalMarks} marks`,
                      },
                      {
                        label: 'Attempts Used',
                        value: `${quiz.attemptsUsed} of ${quiz.maxAttempts}`,
                      },
                      {
                        label: 'Active Attempt',
                        value: quiz.activeAttemptId
                          ? `In progress (ends ${formatDateTimeDisplay(quiz.activeAttemptDeadlineAt)})`
                          : 'None',
                      },
                    ]}
                  />

                  {quiz.instructions && (
                    <div className="admin-phase-instructions">
                      <span className="admin-phase-instructions-label">Quiz Instructions</span>
                      {quiz.instructions}
                    </div>
                  )}

                  <div
                    style={{
                      marginTop: '16px',
                      display: 'flex',
                      flexWrap: 'wrap',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: '12px',
                    }}
                  >
                    {!quiz.eligible ? (
                      <AppAlert tone="danger" title="Not Eligible">
                        Your team is currently marked not eligible to take this assessment.
                      </AppAlert>
                    ) : quiz.activeAttemptId ? (
                      <Link
                        to={`/participant/rounds/quiz/${quiz.quizId}`}
                        className="btn-primary btn-sm ds-btn ds-focusable"
                      >
                        <Play size={14} />
                        <span>Resume Quiz</span>
                      </Link>
                    ) : quiz.canStartNewAttempt ? (
                      <Link
                        to={`/participant/rounds/quiz/${quiz.quizId}`}
                        className="btn-primary btn-sm ds-btn ds-focusable"
                      >
                        <Play size={14} />
                        <span>Start Quiz</span>
                      </Link>
                    ) : hasCompletedOrUsed ? (
                      <Link
                        to={`/participant/rounds/quiz/${quiz.quizId}`}
                        className="btn-secondary btn-sm ds-btn ds-focusable"
                      >
                        <span>View Submission & Result</span>
                        <ArrowRight size={14} />
                      </Link>
                    ) : (
                      <Link
                        to={`/participant/rounds/quiz/${quiz.quizId}`}
                        className="btn-secondary btn-sm ds-btn ds-focusable"
                      >
                        <span>View Quiz Details ({stateBadge.label})</span>
                        <ArrowRight size={14} />
                      </Link>
                    )}
                  </div>
                </AppCard>
              );
            })}
          </div>
        )}
      </AppCard>

      {/* Round 2 — Engineering Ideation & Design */}
      <AppCard
        variant="surface"
        accent="amber"
        padding="lg"
        header={
          <AppSectionHeader
            eyebrow="STAGE 02 · SHORTLISTED TEAMS"
            title={formatRoundHeading(
              2,
              round2Phase?.title,
              'Round 2 — Engineering Ideation & Design'
            )}
            subtitle={
              round2Phase?.description ??
              'Shortlisted teams submit their engineering idea, problem analysis, sketches, drawings, CAD representations, working principle, materials, feasibility, and expected performance.'
            }
            headingAs="h2"
            actions={
              <AppBadge
                tone={round2Badge.tone}
                dot
                icon={round2Unlocked ? <CheckCircle2 size={12} /> : <Clock size={12} />}
              >
                {round2Badge.label}
              </AppBadge>
            }
          />
        }
      >
        {effectiveRound2Decision === 'SHORTLISTED' ? (
          <div className="portal-stack" style={{ gap: '16px' }}>
            <AppAlert tone="success" title="Team Shortlisted for Round 2">
              Your team has been officially shortlisted from Round 1 and has advanced to Round 2 —
              Engineering Ideation &amp; Design.
              {effectiveRound2DecidedAt
                ? ` Decision recorded on ${formatDateTimeDisplay(effectiveRound2DecidedAt)}.`
                : ''}{' '}
              {shortlistStatus
                ? isRound2TeamLeader
                  ? 'As registered Team Leader, you have write access to upload files, save drafts, and finalize your submission once the workspace is open.'
                  : 'Your account has read-only access to the Round 2 workspace; only your registered Team Leader can upload, modify, or finalize submissions.'
                : ''}
            </AppAlert>

            {round2Phase && (
              <AppSpecTable
                rows={[
                  { label: 'Round 2 Status', value: round2Phase.status },
                  {
                    label: 'Submission Window',
                    value:
                      round2Phase.submissionOpenAt && round2Phase.submissionDeadlineAt
                        ? `${formatDateTimeDisplay(
                            round2Phase.submissionOpenAt
                          )} – ${formatDateTimeDisplay(round2Phase.submissionDeadlineAt)}`
                        : 'Schedule will appear here once published',
                  },
                ]}
              />
            )}

            {round2Unlocked ? (
              <div>
                <Link
                  to="/participant/rounds/round-2"
                  className="btn-primary btn-sm ds-btn ds-focusable"
                >
                  <span>Open Round 2 Workspace</span>
                  <ArrowRight size={14} />
                </Link>
              </div>
            ) : (
              <AppAlert tone="info" title="Round 2 Workspace Pending Opening">
                Your team is shortlisted for Round 2. The Round 2 submission workspace will become
                accessible once the organizing committee activates Round 2.
              </AppAlert>
            )}
          </div>
        ) : effectiveRound2Decision === 'NOT_SHORTLISTED' ? (
          <AppAlert tone="warning" title="Not Shortlisted for Round 2">
            Based on the official Round 1 committee review, your team was not shortlisted and cannot
            proceed to Round 2. Thank you for participating in THIRAN 2027 SIMULATHON.
          </AppAlert>
        ) : (
          <AppAlert tone="info" title="Shortlisting Decision: Pending Review">
            Progression to Round 2 depends on official Round 1 evaluation and manual committee
            shortlisting. Your team&apos;s official decision and Round 2 entry point will appear here
            once published.
          </AppAlert>
        )}
      </AppCard>

      {/* Round 3 — Simulation & Hardware Challenge */}
      <AppCard
        variant="surface"
        accent="magenta"
        padding="lg"
        header={
          <AppSectionHeader
            eyebrow="STAGE 03 · GRAND FINALE"
            title={formatRoundHeading(
              3,
              round3Phase?.title,
              'Round 3 — Simulation & Hardware Challenge'
            )}
            subtitle={
              round3Phase?.description ??
              'Final offline competition at Sri Eshwar College of Engineering, Coimbatore.'
            }
            headingAs="h2"
            actions={
              <AppBadge tone={round3Phase?.teamEligibilityStatus === 'FINALIST' || round3Phase?.teamEligibilityStatus === 'ELIGIBLE' ? 'success' : 'neutral'} icon={<Trophy size={12} />}>
                {round3Phase?.teamEligibilityStatus === 'FINALIST' ||
                round3Phase?.teamEligibilityStatus === 'ELIGIBLE'
                  ? 'Finalist Eligible'
                  : 'Finalists Only'}
              </AppBadge>
            }
          />
        }
      >
        <AppSpecTable
          rows={[
            {
              label: 'Venue',
              value: round3Phase?.venue ?? 'Sri Eshwar College of Engineering, Coimbatore',
            },
            {
              label: 'Selection Criteria',
              value: 'Shortlisted Round 2 finalist teams',
            },
            ...(round3Phase?.eventDate
              ? [
                  {
                    label: 'Event Date & Reporting',
                    value: `${round3Phase.eventDate}${
                      round3Phase.reportingTime ? ` · Reporting ${round3Phase.reportingTime}` : ''
                    }`,
                  },
                ]
              : []),
          ]}
        />

        <div style={{ marginTop: '16px' }}>
          <AppAlert tone="info" title={round3Phase ? `Stage Status: ${round3Phase.status}` : 'Coming Soon'}>
            Finalist selection, reporting schedule, and hardware challenge instructions will be
            available here after Round 2 evaluation is completed.
          </AppAlert>
        </div>

        <div
          style={{
            marginTop: '18px',
            display: 'flex',
            alignItems: 'center',
            gap: '16px',
            flexWrap: 'wrap',
            fontSize: '0.84rem',
            color: 'var(--ink-muted)',
          }}
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
            <Calendar size={14} aria-hidden="true" />
            <span>Round schedules update automatically once published</span>
          </span>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
            <CheckCircle2 size={14} aria-hidden="true" />
            <span>Eligibility reflects official committee decisions</span>
          </span>
        </div>
      </AppCard>

      <div>
        <Link to="/participant" className="inline-link ds-focusable">
          <ArrowLeft size={15} />
          <span>Back to Overview</span>
        </Link>
      </div>
    </div>
  );
};

export default ParticipantRoundsPage;
