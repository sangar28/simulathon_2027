import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Award,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock,
  Edit3,
  Eye,
  History,
  RefreshCw,
  SlidersHorizontal,
  Trophy,
  Users,
} from 'lucide-react';
import { QuizFormModal } from '../../components/admin/QuizFormModal';
import { TeamAttemptReviewModal } from '../../components/admin/TeamAttemptReviewModal';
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
import { listAdminPhases } from '../../services/adminPhaseService';
import { listAdminQuizzes } from '../../services/adminQuizService';
import {
  getQuizLeaderboard,
  listPhaseShortlistHistory,
} from '../../services/adminRound1Service';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminQuiz,
  AdminQuizLeaderboardResponse,
  AdminShortlistHistoryEntry,
  CompetitionPhase,
  LeaderboardQualificationFilter,
  LeaderboardShortlistFilter,
  LeaderboardSortField,
  TeamPhaseEligibilityStatus,
} from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

const PAGE_SIZE = 25;

const QUALIFICATION_OPTIONS = [
  { value: 'ALL', label: 'All Qualification States' },
  { value: 'MEETS_QUALIFYING', label: 'Meets Qualifying Mark' },
  { value: 'BELOW_QUALIFYING', label: 'Below Qualifying Mark' },
];

const SHORTLIST_FILTER_OPTIONS = [
  { value: 'ALL', label: 'All Shortlist Decisions' },
  { value: 'SHORTLISTED', label: 'Shortlisted' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'PENDING_REVIEW', label: 'Pending Review' },
];

const SORT_OPTIONS = [
  { value: 'RANK:ASC', label: 'Leaderboard Rank (1 → N)' },
  { value: 'TEAM_AVERAGE_SCORE:DESC', label: 'Team Average (High → Low)' },
  { value: 'TEAM_AVERAGE_SCORE:ASC', label: 'Team Average (Low → High)' },
  { value: 'COMPLETED_ATTEMPTS:DESC', label: 'Completed Attempts (High → Low)' },
  { value: 'TEAM_NAME:ASC', label: 'Team Name (A → Z)' },
  { value: 'TEAM_REGISTRATION_ID:ASC', label: 'Registration ID (A → Z)' },
];

const STATUS_TONE: Record<TeamPhaseEligibilityStatus, AppBadgeTone> = {
  NOT_ELIGIBLE: 'neutral',
  ELIGIBLE: 'blue',
  IN_PROGRESS: 'gold',
  SUBMITTED: 'blue',
  SHORTLISTED: 'success',
  REJECTED: 'danger',
  FINALIST: 'magenta',
  WINNER: 'gold',
};

function getDecisionLabel(status: TeamPhaseEligibilityStatus): string {
  if (status === 'SHORTLISTED') return 'SHORTLISTED';
  if (status === 'REJECTED') return 'REJECTED';
  return 'PENDING REVIEW';
}

export const AdminShortlistingPage: React.FC = () => {
  const { accessToken } = useAdminAuth();

  const [quizzes, setQuizzes] = useState<AdminQuiz[]>([]);
  const [phases, setPhases] = useState<CompetitionPhase[]>([]);
  const [selectedQuizId, setSelectedQuizId] = useState<string>('');
  const [isLoadingQuizzes, setIsLoadingQuizzes] = useState(true);
  const [quizLoadError, setQuizLoadError] = useState<string | null>(null);

  const [searchInput, setSearchInput] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [selectedCollege, setSelectedCollege] = useState('');
  const [qualificationFilter, setQualificationFilter] =
    useState<LeaderboardQualificationFilter>('ALL');
  const [shortlistFilter, setShortlistFilter] =
    useState<LeaderboardShortlistFilter>('ALL');
  const [sortOption, setSortOption] = useState('RANK:ASC');
  const [page, setPage] = useState(0);

  const [leaderboard, setLeaderboard] = useState<AdminQuizLeaderboardResponse | null>(null);
  const [history, setHistory] = useState<AdminShortlistHistoryEntry[]>([]);
  const [isLoadingBoard, setIsLoadingBoard] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [boardError, setBoardError] = useState<string | null>(null);

  const [reviewTeamId, setReviewTeamId] = useState<string | null>(null);
  const [editQuizModalOpen, setEditQuizModalOpen] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  // Debounce search query
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch((prev) => {
        if (prev !== searchInput.trim()) {
          setPage(0);
        }
        return searchInput.trim();
      });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const [sortBy, sortDir] = sortOption.split(':') as [
    LeaderboardSortField,
    'ASC' | 'DESC',
  ];

  const loadQuizzes = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken) {
        setIsLoadingQuizzes(false);
        return;
      }

      setIsLoadingQuizzes(true);
      setQuizLoadError(null);

      try {
        const [quizList, phaseList] = await Promise.all([
          listAdminQuizzes(accessToken, 'ROUND_1', signal),
          listAdminPhases(accessToken, signal).catch(() => [] as CompetitionPhase[]),
        ]);
        setQuizzes(quizList);
        setPhases(phaseList);
        setSelectedQuizId((prev) => {
          if (prev && quizList.some((q) => q.id === prev)) return prev;
          const openQuiz = quizList.find((q) => q.status === 'OPEN');
          return openQuiz?.id ?? quizList[0]?.id ?? '';
        });
      } catch (err) {
        if (signal?.aborted) return;
        setQuizLoadError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to load Round 1 quizzes for leaderboard review.'
        );
      } finally {
        if (!signal?.aborted) {
          setIsLoadingQuizzes(false);
        }
      }
    },
    [accessToken]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadQuizzes(controller.signal);
    return () => controller.abort();
  }, [loadQuizzes]);

  const loadLeaderboardAndHistory = useCallback(
    async (options: { backgroundRefresh?: boolean; signal?: AbortSignal } = {}) => {
      if (!accessToken || !selectedQuizId) {
        setIsLoadingBoard(false);
        setIsRefreshing(false);
        return;
      }

      if (options.backgroundRefresh) {
        setIsRefreshing(true);
      } else {
        setIsLoadingBoard(true);
      }
      setBoardError(null);

      try {
        const [boardData, historyData] = await Promise.all([
          getQuizLeaderboard(
            selectedQuizId,
            {
              search: debouncedSearch || undefined,
              college: selectedCollege || undefined,
              qualificationStatus: qualificationFilter,
              shortlistDecision: shortlistFilter,
              sortBy,
              sortDir,
              page,
              size: PAGE_SIZE,
            },
            accessToken,
            options.signal
          ),
          listPhaseShortlistHistory('ROUND_1', accessToken, options.signal),
        ]);
        setLeaderboard(boardData);
        setHistory(historyData);
      } catch (err) {
        if (options.signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        setBoardError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to load leaderboard and shortlist records.'
        );
      } finally {
        if (!options.signal?.aborted) {
          setIsLoadingBoard(false);
          setIsRefreshing(false);
        }
      }
    },
    [
      accessToken,
      selectedQuizId,
      debouncedSearch,
      selectedCollege,
      qualificationFilter,
      shortlistFilter,
      sortBy,
      sortDir,
      page,
    ]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadLeaderboardAndHistory({ signal: controller.signal });
    return () => controller.abort();
  }, [loadLeaderboardAndHistory]);

  const activeQuiz = useMemo(
    () => quizzes.find((q) => q.id === selectedQuizId) ?? null,
    [quizzes, selectedQuizId]
  );

  const collegeOptions = useMemo(
    () => [
      { value: '', label: 'All Colleges' },
      ...(leaderboard?.availableColleges ?? []).map((college) => ({
        value: college,
        label: college,
      })),
    ],
    [leaderboard]
  );

  const quizSelectOptions = useMemo(
    () =>
      quizzes.map((q) => ({
        value: q.id,
        label: `${q.title} (${q.status})`,
      })),
    [quizzes]
  );

  const totalTeams = leaderboard?.totalTeams ?? 0;
  const currentPage = leaderboard?.page ?? 0;
  const totalPages = leaderboard?.totalPages ?? 0;

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="ROUND 1 LEADERBOARD & ROUND 2 SHORTLISTING"
          title="Shortlisting Management"
          subtitle="Review team scores computed from every registered member's highest completed attempt, inspect individual submissions, and manually shortlist teams for Round 2."
          headingAs="h2"
          actions={
            <div className="admin-action-row">
              {activeQuiz && (
                <AppButton
                  variant="secondary"
                  size="sm"
                  leftIcon={<Edit3 size={14} />}
                  onClick={() => setEditQuizModalOpen(true)}
                >
                  Update Qualifying Mark / Visibility
                </AppButton>
              )}
              <AppButton
                variant="primary"
                size="sm"
                loading={isRefreshing}
                disabled={isLoadingBoard || isRefreshing || !selectedQuizId}
                leftIcon={<RefreshCw size={14} />}
                onClick={() => void loadLeaderboardAndHistory({ backgroundRefresh: true })}
              >
                {isRefreshing ? 'Refreshing...' : 'Refresh Board'}
              </AppButton>
            </div>
          }
        />

        {statusMessage && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert
              tone="success"
              title="Updated Successfully"
              onDismiss={() => setStatusMessage(null)}
            >
              {statusMessage}
            </AppAlert>
          </div>
        )}

        {quizLoadError && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert tone="danger" title="Quiz Lookup Failed">
              {quizLoadError}
            </AppAlert>
          </div>
        )}

        {!isLoadingQuizzes && quizzes.length === 0 ? (
          <div style={{ marginTop: '20px' }}>
            <AppAlert tone="info" title="No Round 1 Quizzes Configured">
              Create and publish a Round 1 quiz in Quiz Management before reviewing the leaderboard
              or applying shortlist decisions.
            </AppAlert>
          </div>
        ) : (
          <div
            className="ds-form-grid-2"
            style={{ marginTop: '20px', alignItems: 'end' }}
          >
            <AppSelect
              label="Round 1 Quiz"
              options={quizSelectOptions}
              value={selectedQuizId}
              disabled={isLoadingQuizzes}
              onChange={(e) => {
                setSelectedQuizId(e.target.value);
                setPage(0);
              }}
            />
            {activeQuiz && (
              <div
                style={{
                  display: 'flex',
                  flexWrap: 'wrap',
                  gap: '8px',
                  alignItems: 'center',
                  paddingBottom: '6px',
                }}
              >
                <AppBadge tone="blue" icon={<SlidersHorizontal size={12} />}>
                  Qualifying Mark: {activeQuiz.qualifyingMark.toFixed(2)}
                </AppBadge>
                <AppBadge
                  tone={
                    activeQuiz.resultsVisibleImmediately || activeQuiz.resultsPublished
                      ? 'success'
                      : 'gold'
                  }
                >
                  {activeQuiz.resultsVisibleImmediately || activeQuiz.resultsPublished
                    ? 'Results Visible to Participants'
                    : 'Results Hidden Until Published'}
                </AppBadge>
              </div>
            )}
          </div>
        )}
      </AppCard>

      {selectedQuizId && (
        <>
          {/* Summary KPI Strip */}
          <section aria-label="Leaderboard Summary Statistics" className="admin-stat-grid">
            <AppCard variant="panel" accent="blue" padding="md">
              <div className="admin-stat-card">
                <div className="admin-stat-top">
                  <span className="admin-stat-label">Qualified Teams</span>
                  <div className="admin-stat-icon" aria-hidden="true">
                    <Trophy size={18} />
                  </div>
                </div>
                <div className="admin-stat-value">
                  {leaderboard ? leaderboard.qualifiedTeamsCount : '—'}
                </div>
                <div className="admin-stat-note">
                  Meeting qualifying mark (
                  {leaderboard ? leaderboard.qualifyingMark.toFixed(2) : '—'})
                </div>
              </div>
            </AppCard>

            <AppCard variant="panel" accent="amber" padding="md">
              <div className="admin-stat-card">
                <div className="admin-stat-top">
                  <span className="admin-stat-label">Shortlisted</span>
                  <div className="admin-stat-icon" aria-hidden="true">
                    <CheckCircle2 size={18} />
                  </div>
                </div>
                <div className="admin-stat-value">
                  {leaderboard ? leaderboard.shortlistedTeamsCount : '—'}
                </div>
                <div className="admin-stat-note">Manually approved for Round 2</div>
              </div>
            </AppCard>

            <AppCard variant="panel" accent="magenta" padding="md">
              <div className="admin-stat-card">
                <div className="admin-stat-top">
                  <span className="admin-stat-label">Pending Review</span>
                  <div className="admin-stat-icon" aria-hidden="true">
                    <Clock size={18} />
                  </div>
                </div>
                <div className="admin-stat-value">
                  {leaderboard ? leaderboard.pendingReviewTeamsCount : '—'}
                </div>
                <div className="admin-stat-note">Awaiting committee decision</div>
              </div>
            </AppCard>

            <AppCard variant="panel" accent="blue" padding="md">
              <div className="admin-stat-card">
                <div className="admin-stat-top">
                  <span className="admin-stat-label">Rejected</span>
                  <div className="admin-stat-icon" aria-hidden="true">
                    <Users size={18} />
                  </div>
                </div>
                <div className="admin-stat-value">
                  {leaderboard ? leaderboard.rejectedTeamsCount : '—'}
                </div>
                <div className="admin-stat-note">Recorded as not shortlisted</div>
              </div>
            </AppCard>
          </section>

          {/* Filters + Leaderboard Table */}
          <AppCard variant="surface" accent="blue" padding="lg">
            <div className="portal-grid-3" style={{ gap: '14px', marginBottom: '20px' }}>
              <AppInput
                label="Search Team or Reg ID"
                placeholder="e.g. TH27-SIM or Alpha..."
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
              />

              <AppSelect
                label="College Filter"
                options={collegeOptions}
                value={selectedCollege}
                onChange={(e) => {
                  setSelectedCollege(e.target.value);
                  setPage(0);
                }}
              />

              <AppSelect
                label="Sort Order"
                options={SORT_OPTIONS}
                value={sortOption}
                onChange={(e) => {
                  setSortOption(e.target.value);
                  setPage(0);
                }}
              />

              <AppSelect
                label="Qualification Status"
                options={QUALIFICATION_OPTIONS}
                value={qualificationFilter}
                onChange={(e) => {
                  setQualificationFilter(e.target.value as LeaderboardQualificationFilter);
                  setPage(0);
                }}
              />

              <AppSelect
                label="Shortlist Decision"
                options={SHORTLIST_FILTER_OPTIONS}
                value={shortlistFilter}
                onChange={(e) => {
                  setShortlistFilter(e.target.value as LeaderboardShortlistFilter);
                  setPage(0);
                }}
              />
            </div>

            {boardError && (
              <div style={{ marginBottom: '18px' }}>
                <AppAlert tone="danger" title="Leaderboard Error">
                  <div
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: '12px',
                      flexWrap: 'wrap',
                    }}
                  >
                    <span>{boardError}</span>
                    <AppButton
                      variant="secondary"
                      size="sm"
                      onClick={() => void loadLeaderboardAndHistory()}
                    >
                      Retry
                    </AppButton>
                  </div>
                </AppAlert>
              </div>
            )}

            {isLoadingBoard && !leaderboard ? (
              <div
                role="status"
                aria-live="polite"
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '10px',
                  padding: '24px 0',
                  color: 'var(--ink-secondary)',
                  fontSize: '0.92rem',
                }}
              >
                <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
                <span>Calculating rankings and loading leaderboard...</span>
              </div>
            ) : leaderboard && leaderboard.entries.length === 0 ? (
              <div className="admin-empty-state" role="status">
                <div className="admin-empty-icon" aria-hidden="true">
                  <Award size={20} />
                </div>
                <h4 className="admin-empty-title">No matching teams found</h4>
                <p className="admin-empty-copy">
                  {debouncedSearch ||
                  selectedCollege ||
                  qualificationFilter !== 'ALL' ||
                  shortlistFilter !== 'ALL'
                    ? 'Try clearing your search or filter selections.'
                    : 'Registered participating teams will appear on the leaderboard automatically.'}
                </p>
              </div>
            ) : leaderboard ? (
              <>
                <div className="ds-table-wrap">
                  <table className="ds-table">
                    <thead>
                      <tr>
                        <th>Rank</th>
                        <th>Reg ID</th>
                        <th>Team & College</th>
                        <th>Participation</th>
                        <th>Team Score</th>
                        <th>Qualifying</th>
                        <th>Shortlist Decision</th>
                        <th>Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {leaderboard.entries.map((entry) => {
                        const notYetAttempted = Math.max(
                          0,
                          entry.totalRegisteredMembers - entry.attemptedMembersCount
                        );
                        return (
                          <tr key={entry.teamId}>
                            <td className="mono" style={{ fontWeight: 700 }}>
                              #{entry.rank}
                            </td>
                            <td className="mono" style={{ fontWeight: 600 }}>
                              {entry.teamRegistrationId}
                            </td>
                            <td>
                              <div style={{ fontWeight: 600, color: 'var(--ink-primary)' }}>
                                {entry.teamName}
                              </div>
                              <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                                {entry.collegeName}
                              </div>
                            </td>
                            <td>
                              <div style={{ fontSize: '0.84rem', fontWeight: 600 }}>
                                {entry.completedAttemptsCount} / {entry.totalRegisteredMembers}{' '}
                                completed
                              </div>
                              <div style={{ fontSize: '0.76rem', color: 'var(--ink-muted)' }}>
                                {notYetAttempted} not attempted
                              </div>
                            </td>
                            <td>
                              <div className="mono" style={{ fontWeight: 700 }}>
                                {entry.teamAverageScore.toFixed(2)} avg
                              </div>
                              <div className="mono" style={{ fontSize: '0.76rem', color: 'var(--ink-muted)' }}>
                                {entry.totalScoreSum.toFixed(2)} sum
                              </div>
                            </td>
                            <td>
                              <AppBadge tone={entry.meetsQualifyingMark ? 'success' : 'neutral'}>
                                {entry.meetsQualifyingMark ? 'Qualified' : 'Below Cutoff'}
                              </AppBadge>
                              <div className="mono" style={{ fontSize: '0.74rem', color: 'var(--ink-muted)', marginTop: '3px' }}>
                                Cutoff {entry.qualifyingMark.toFixed(2)}
                              </div>
                            </td>
                            <td>
                              <AppBadge tone={STATUS_TONE[entry.round1Status]} dot>
                                {getDecisionLabel(entry.round1Status)}
                              </AppBadge>
                            </td>
                            <td>
                              <AppButton
                                variant="secondary"
                                size="sm"
                                leftIcon={<Eye size={14} />}
                                onClick={() => setReviewTeamId(entry.teamId)}
                              >
                                Review & Decide
                              </AppButton>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>

                <div
                  style={{
                    marginTop: '18px',
                    display: 'flex',
                    flexWrap: 'wrap',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '12px',
                  }}
                >
                  <div style={{ fontSize: '0.84rem', color: 'var(--ink-secondary)' }}>
                    Showing {leaderboard.entries.length} of {totalTeams} filtered teams · Page{' '}
                    {totalPages === 0 ? 0 : currentPage + 1} of {totalPages}
                  </div>

                  <div className="admin-action-row">
                    <AppButton
                      variant="secondary"
                      size="sm"
                      leftIcon={<ChevronLeft size={14} />}
                      disabled={currentPage <= 0 || isLoadingBoard}
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                    >
                      Previous
                    </AppButton>
                    <AppButton
                      variant="secondary"
                      size="sm"
                      rightIcon={<ChevronRight size={14} />}
                      disabled={currentPage + 1 >= totalPages || isLoadingBoard}
                      onClick={() => setPage((p) => p + 1)}
                    >
                      Next
                    </AppButton>
                  </div>
                </div>
              </>
            ) : null}
          </AppCard>

          {/* Global Shortlist Audit History */}
          <AppCard
            variant="surface"
            accent="magenta"
            padding="lg"
            header={
              <AppSectionHeader
                eyebrow="IMMUTABLE AUDIT LOG"
                title="Round 1 → Round 2 Shortlist Decision History"
                subtitle="Chronological committee audit trail preserving every shortlist and rejection record."
                headingAs="h3"
                actions={<History size={18} color="var(--event-magenta)" aria-hidden="true" />}
              />
            }
          >
            {history.length === 0 ? (
              <div className="admin-empty-state" role="status">
                <div className="admin-empty-icon" aria-hidden="true">
                  <History size={20} />
                </div>
                <h4 className="admin-empty-title">No shortlist decisions recorded yet</h4>
                <p className="admin-empty-copy">
                  Open any team above to inspect individual member scores and record an explicit
                  Round 2 shortlist or rejection decision.
                </p>
              </div>
            ) : (
              <div className="ds-table-wrap">
                <table className="ds-table">
                  <thead>
                    <tr>
                      <th>Team</th>
                      <th>Decision</th>
                      <th>Transition</th>
                      <th>Score / Threshold</th>
                      <th>Deciding Admin</th>
                      <th>Timestamp</th>
                      <th>Remarks</th>
                    </tr>
                  </thead>
                  <tbody>
                    {history.map((item) => (
                      <tr key={item.decisionId}>
                        <td>
                          <div style={{ fontWeight: 600 }}>{item.teamName}</div>
                          <div className="mono" style={{ fontSize: '0.76rem', color: 'var(--ink-muted)' }}>
                            {item.teamRegistrationId}
                          </div>
                        </td>
                        <td>
                          <AppBadge
                            tone={
                              item.decision === 'SHORTLISTED'
                                ? 'success'
                                : item.decision === 'REJECTED'
                                  ? 'danger'
                                  : 'neutral'
                            }
                            dot
                          >
                            {item.decision}
                          </AppBadge>
                        </td>
                        <td className="mono" style={{ fontSize: '0.8rem' }}>
                          {item.previousStatus} → {item.newStatus}
                        </td>
                        <td className="mono" style={{ fontSize: '0.82rem' }}>
                          {item.referenceScore !== null ? item.referenceScore.toFixed(2) : '—'} /{' '}
                          {item.qualifyingThresholdSnapshot !== null
                            ? item.qualifyingThresholdSnapshot.toFixed(2)
                            : '—'}
                        </td>
                        <td className="mono" style={{ fontSize: '0.82rem' }}>
                          {item.decidedByAdminUsername}
                        </td>
                        <td style={{ fontSize: '0.8rem' }}>
                          {formatDateTimeDisplay(item.decidedAt)}
                        </td>
                        <td style={{ fontSize: '0.82rem', maxWidth: '240px' }}>
                          {item.remarks ?? '—'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </AppCard>
        </>
      )}

      <TeamAttemptReviewModal
        open={reviewTeamId !== null}
        quizId={selectedQuizId || null}
        teamId={reviewTeamId}
        onClose={() => setReviewTeamId(null)}
        onDecisionApplied={(response) => {
          setStatusMessage(
            `Recorded ${response.decision} for ${response.teamName} (${response.teamRegistrationId}).`
          );
          void loadLeaderboardAndHistory({ backgroundRefresh: true });
        }}
      />

      {activeQuiz && (
        <QuizFormModal
          open={editQuizModalOpen}
          mode="edit"
          quiz={activeQuiz}
          phases={phases}
          onClose={() => setEditQuizModalOpen(false)}
          onSaved={(updatedQuiz) => {
            setEditQuizModalOpen(false);
            setQuizzes((prev) =>
              prev.map((q) => (q.id === updatedQuiz.id ? updatedQuiz : q))
            );
            setStatusMessage(
              `Updated "${updatedQuiz.title}" (qualifying mark ${updatedQuiz.qualifyingMark.toFixed(
                2
              )}) and recalculated team qualification statuses.`
            );
            void loadLeaderboardAndHistory({ backgroundRefresh: true });
          }}
        />
      )}
    </div>
  );
};

export default AdminShortlistingPage;
