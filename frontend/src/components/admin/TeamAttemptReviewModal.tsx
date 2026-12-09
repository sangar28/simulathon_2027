import React, { useCallback, useEffect, useState } from 'react';
import { Award, CheckCircle2, Clock, RefreshCw, ShieldAlert, XCircle } from 'lucide-react';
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
import {
  applyTeamShortlistDecision,
  getTeamAttemptReview,
  getTeamShortlistHistory,
} from '../../services/adminRound1Service';
import { ApiClientError } from '../../services/apiClient';
import { normalizeTeamAttemptReviewResponse } from '../../utils/adminReviewNormalizer';
import type {
  AdminShortlistDecisionResponse,
  AdminShortlistHistoryEntry,
  AdminTeamAttemptReviewResponse,
  ManualShortlistDecision,
  QuizAttemptStatus,
  ShortlistDecisionType,
  TeamPhaseEligibilityStatus,
} from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

export interface TeamAttemptReviewModalProps {
  open: boolean;
  quizId: string | null;
  teamId: string | null;
  onClose: () => void;
  onDecisionApplied: (response: AdminShortlistDecisionResponse) => void;
}

const ATTEMPT_STATUS_TONE: Record<'NOT_STARTED' | QuizAttemptStatus, AppBadgeTone> = {
  NOT_STARTED: 'neutral',
  IN_PROGRESS: 'gold',
  SUBMITTED: 'success',
  AUTO_SUBMITTED: 'blue',
  EXPIRED: 'danger',
  CANCELLED: 'neutral',
};

const TEAM_STATUS_TONE: Record<TeamPhaseEligibilityStatus, AppBadgeTone> = {
  NOT_ELIGIBLE: 'neutral',
  ELIGIBLE: 'blue',
  IN_PROGRESS: 'gold',
  SUBMITTED: 'blue',
  SHORTLISTED: 'success',
  REJECTED: 'danger',
  FINALIST: 'magenta',
  WINNER: 'gold',
};

const HISTORY_DECISION_TONE: Record<ShortlistDecisionType, AppBadgeTone> = {
  SHORTLISTED: 'success',
  REJECTED: 'danger',
  ELIGIBILITY_GRANTED: 'blue',
  ELIGIBILITY_REVOKED: 'gold',
  EVALUATION_UPDATED: 'neutral',
};

export const TeamAttemptReviewModal: React.FC<TeamAttemptReviewModalProps> = ({
  open,
  quizId,
  teamId,
  onClose,
  onDecisionApplied,
}) => {
  const { accessToken } = useAdminAuth();

  const [review, setReview] = useState<AdminTeamAttemptReviewResponse | null>(null);
  const [history, setHistory] = useState<AdminShortlistHistoryEntry[]>([]);
  const [isLoading, setIsLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedDecision, setSelectedDecision] = useState<ManualShortlistDecision>('SHORTLISTED');
  const [remarks, setRemarks] = useState('');
  const [pendingConfirm, setPendingConfirm] = useState(false);
  const [isSubmittingDecision, setIsSubmittingDecision] = useState(false);
  const [decisionError, setDecisionError] = useState<string | null>(null);
  const [decisionSuccess, setDecisionSuccess] = useState<string | null>(null);

  const loadTeamDetails = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken || !quizId || !teamId) return;

      setIsLoading(true);
      setLoadError(null);

      try {
        const [reviewData, historyData] = await Promise.all([
          getTeamAttemptReview(quizId, teamId, accessToken, signal),
          getTeamShortlistHistory('ROUND_1', teamId, accessToken, signal),
        ]);
        const normalizedReview = normalizeTeamAttemptReviewResponse(reviewData);
        setReview(normalizedReview);
        setHistory(Array.isArray(historyData) ? historyData : []);
        setSelectedDecision(
          normalizedReview.round1Status === 'SHORTLISTED' ? 'REJECTED' : 'SHORTLISTED'
        );
      } catch (err) {
        if (signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        setLoadError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to load team attempt review and decision history.'
        );
      } finally {
        if (!signal?.aborted) {
          setIsLoading(false);
        }
      }
    },
    [accessToken, quizId, teamId]
  );

  useEffect(() => {
    if (!open || !quizId || !teamId) {
      setReview(null);
      setHistory([]);
      setLoadError(null);
      setRemarks('');
      setPendingConfirm(false);
      setDecisionError(null);
      setDecisionSuccess(null);
      return;
    }

    const controller = new AbortController();
    void loadTeamDetails(controller.signal);
    return () => controller.abort();
  }, [open, quizId, teamId, loadTeamDetails]);

  const handleClose = () => {
    if (isSubmittingDecision) return;
    onClose();
  };

  const isSameAsCurrentDecision = Boolean(
    review &&
      ((selectedDecision === 'SHORTLISTED' && review.round1Status === 'SHORTLISTED') ||
        (selectedDecision === 'REJECTED' && review.round1Status === 'REJECTED'))
  );

  const handleConfirmDecision = async () => {
    if (!accessToken || !quizId || !teamId || isSubmittingDecision || isSameAsCurrentDecision) {
      return;
    }

    setIsSubmittingDecision(true);
    setDecisionError(null);
    setDecisionSuccess(null);

    try {
      const response = await applyTeamShortlistDecision(
        'ROUND_1',
        teamId,
        {
          decision: selectedDecision,
          remarks: remarks.trim() ? remarks.trim() : null,
          quizId,
        },
        accessToken
      );

      setPendingConfirm(false);
      setRemarks('');
      setDecisionSuccess(
        `Decision recorded: ${response.teamName} is now ${response.decision} (Round 2 status: ${response.targetPhaseStatus.eligibilityStatus}).`
      );
      await loadTeamDetails();
      onDecisionApplied(response);
    } catch (err) {
      setDecisionError(
        err instanceof ApiClientError
          ? err.message
          : 'Unable to record shortlist decision right now. Please try again.'
      );
    } finally {
      setIsSubmittingDecision(false);
    }
  };

  return (
    <AppModal
      open={open}
      onClose={handleClose}
      closeOnBackdrop={!isSubmittingDecision}
      maxWidth={880}
      eyebrow="TEAM ATTEMPT REVIEW & MANUAL SHORTLISTING"
      title={review ? `${review.teamName} (${review.teamRegistrationId})` : 'Team Attempt Review'}
      footer={
        <>
          {review && (
            <AppButton
              variant="secondary"
              size="sm"
              leftIcon={<RefreshCw size={14} />}
              disabled={isLoading || isSubmittingDecision}
              onClick={() => void loadTeamDetails()}
            >
              Refresh Review
            </AppButton>
          )}
          <AppButton variant="secondary" disabled={isSubmittingDecision} onClick={handleClose}>
            Close
          </AppButton>
        </>
      }
    >
      {isLoading && !review ? (
        <div
          role="status"
          aria-live="polite"
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '10px',
            padding: '20px 0',
            color: 'var(--ink-secondary)',
            fontSize: '0.92rem',
          }}
        >
          <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
          <span>Loading participant attempts and shortlist audit history...</span>
        </div>
      ) : loadError ? (
        <AppAlert tone="danger" title="Unable to Load Team Review">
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
            <AppButton variant="secondary" size="sm" onClick={() => void loadTeamDetails()}>
              Retry
            </AppButton>
          </div>
        </AppAlert>
      ) : review ? (
        <div className="portal-stack" style={{ gap: '20px' }}>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '8px', alignItems: 'center' }}>
            <AppBadge tone={TEAM_STATUS_TONE[review.round1Status]} dot>
              Round 1: {review.round1Status}
            </AppBadge>
            <AppBadge tone={review.shortlistedForRound2 ? 'success' : 'neutral'}>
              {review.shortlistedForRound2 ? 'Shortlisted for Round 2' : 'Not Shortlisted for Round 2'}
            </AppBadge>
            <AppBadge tone={review.meetsQualifyingMark ? 'blue' : 'gold'}>
              {review.meetsQualifyingMark ? 'Meets Qualifying Mark' : 'Below Qualifying Mark'}
            </AppBadge>
            <AppBadge tone={review.hasFlaggedAttempts ? 'danger' : 'neutral'} dot>
              Security Events: {review.totalSecurityEvents}
            </AppBadge>
            {review.hasFlaggedAttempts && (
              <AppBadge tone="danger" icon={<ShieldAlert size={12} />}>
                Manual Review Flagged ({review.flaggedAttemptsCount})
              </AppBadge>
            )}
          </div>

          {review.hasFlaggedAttempts && (
            <AppAlert tone="warning" title="Examination Security Signals Recorded">
              One or more attempts reached the configured security warning threshold and were
              flagged for manual administrator review. Quiz scores remain unchanged.
            </AppAlert>
          )}

          <AppSpecTable
            rows={[
              { label: 'College', value: review.collegeName },
              {
                label: 'Team Aggregate Score',
                value: `${review.teamAverageScore.toFixed(2)} avg (${review.totalScoreSum.toFixed(
                  2
                )} sum / ${review.totalRegisteredMembers} registered members)`,
                mono: true,
              },
              {
                label: 'Qualifying Mark',
                value: review.qualifyingMark.toFixed(2),
                mono: true,
              },
              {
                label: 'Member Completion',
                value: `${review.completedAttemptsCount} completed · ${review.absentMembersCount} not completed (${review.attemptedMembersCount} started)`,
              },
            ]}
          />

          {/* Individual Member Attempts */}
          <AppCard
            variant="panel"
            accent="blue"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="INDIVIDUAL SCORES"
                title="Registered Member Attempts"
                subtitle="Absent members contribute 0 to the denominator of total registered team size."
                headingAs="h3"
              />
            }
          >
            <div className="ds-table-wrap">
              {review.members.length === 0 ? (
                <p style={{ margin: 0, fontSize: '0.88rem', color: 'var(--ink-muted)' }}>
                  No registered team members were found for this team.
                </p>
              ) : (
                <table className="ds-table">
                  <thead>
                    <tr>
                      <th>Member</th>
                      <th>Dept &amp; Role</th>
                      <th>Status</th>
                      <th>Counted Score</th>
                      <th>Attempt Details</th>
                    </tr>
                  </thead>
                  <tbody>
                    {review.members.map((member) => {
                      const statusKey = member.attemptStatus;
                      const badgeTone = ATTEMPT_STATUS_TONE[statusKey] ?? 'neutral';
                      return (
                        <tr key={member.participantId}>
                          <td>
                            <div style={{ fontWeight: 600, color: 'var(--ink-primary)' }}>
                              {member.fullName}
                            </div>
                            <div className="mono" style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                              {member.email}
                            </div>
                          </td>
                          <td>
                            <div>{member.department}</div>
                            <div style={{ fontSize: '0.76rem', color: 'var(--ink-muted)' }}>
                              {member.role}
                            </div>
                          </td>
                          <td>
                            <AppBadge tone={badgeTone} dot>
                              {member.attemptStatus}
                            </AppBadge>
                            {(member.totalSecurityEvents > 0 || member.flaggedForReview) && (
                              <div style={{ marginTop: '6px', display: 'grid', gap: '3px', fontSize: '0.75rem' }}>
                                {member.flaggedForReview && (
                                  <AppBadge tone="danger">Flagged for Review</AppBadge>
                                )}
                                <span style={{ color: 'var(--ink-muted)' }}>
                                  Tab: {member.tabSwitchCount} · FS Exit: {member.fullscreenExitCount} ·
                                  Total: {member.totalSecurityEvents}
                                </span>
                              </div>
                            )}
                          </td>
                          <td className="mono" style={{ fontWeight: 700 }}>
                            {member.individualScore.toFixed(2)}
                            {member.countedAttemptNumber !== null && (
                              <div style={{ fontSize: '0.72rem', fontWeight: 500, color: 'var(--ink-muted)' }}>
                                Attempt #{member.countedAttemptNumber}
                              </div>
                            )}
                          </td>
                          <td>
                            {member.attempts.length === 0 ? (
                              <span style={{ fontSize: '0.82rem', color: 'var(--ink-muted)' }}>
                                No attempts recorded
                              </span>
                            ) : (
                              <div style={{ display: 'grid', gap: '6px' }}>
                                {member.attempts.map((a) => (
                                  <div
                                    key={a.attemptId}
                                    style={{
                                      fontSize: '0.8rem',
                                      padding: '6px 8px',
                                      borderRadius: '6px',
                                      background: '#ffffff',
                                      border: '1px solid var(--border-light)',
                                    }}
                                  >
                                    <div
                                      style={{
                                        display: 'flex',
                                        justifyContent: 'space-between',
                                        gap: '8px',
                                        flexWrap: 'wrap',
                                        fontWeight: 600,
                                      }}
                                    >
                                      <span>
                                        #{a.attemptNumber} · {a.status}
                                        {a.autoSubmitted ? ' (Auto)' : ''}
                                      </span>
                                      <span className="mono">
                                        {a.score !== null ? `${a.score.toFixed(2)} pts` : 'In Progress'}
                                        {a.usedInTeamScore ? ' ★' : ''}
                                      </span>
                                    </div>
                                    <div style={{ color: 'var(--ink-muted)', marginTop: '2px' }}>
                                      Answered {a.answeredCount}/{a.totalQuestions} · Started{' '}
                                      {a.startedAt ? formatDateTimeDisplay(a.startedAt) : '—'}
                                    </div>
                                    <div
                                      style={{
                                        marginTop: '6px',
                                        paddingTop: '6px',
                                        borderTop: '1px dashed var(--border-light)',
                                        fontSize: '0.75rem',
                                      }}
                                    >
                                      <div
                                        style={{
                                          fontWeight: 600,
                                          color: a.flaggedForReview
                                            ? 'var(--ds-danger-ink)'
                                            : 'var(--ink-secondary)',
                                        }}
                                      >
                                        Security: {a.suspiciousEventCount} events (Tab:{' '}
                                        {a.tabSwitchCount}, FS Exit: {a.fullscreenExitCount})
                                        {a.flaggedForReview && a.reviewFlagReason
                                          ? ` — ${a.reviewFlagReason}`
                                          : ''}
                                      </div>
                                      {a.securityEvents.length === 0 ? (
                                        <div style={{ color: 'var(--ink-muted)', marginTop: '3px' }}>
                                          No security events recorded for this attempt.
                                        </div>
                                      ) : (
                                        <div style={{ display: 'grid', gap: '3px', marginTop: '4px' }}>
                                          {a.securityEvents.map((evt) => (
                                            <div
                                              key={evt.eventId}
                                              className="mono"
                                              style={{ color: 'var(--ink-muted)' }}
                                            >
                                              [{evt.severity}] {evt.eventType} at{' '}
                                              {evt.occurredAt
                                                ? formatDateTimeDisplay(evt.occurredAt)
                                                : '—'}
                                              {evt.eventDetails ? ` (${evt.eventDetails})` : ''}
                                            </div>
                                          ))}
                                        </div>
                                      )}
                                    </div>
                                  </div>
                                ))}
                              </div>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              )}
            </div>
          </AppCard>

          {/* Manual Shortlisting Control */}
          <AppCard
            variant="panel"
            accent="amber"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="COMMITTEE DECISION"
                title="Manual Round 2 Shortlist Decision"
                subtitle="Qualifying mark does not auto-shortlist teams. Record or update an explicit committee decision."
                headingAs="h3"
                actions={<Award size={18} color="var(--event-amber)" aria-hidden="true" />}
              />
            }
          >
            <div className="portal-stack" style={{ gap: '14px' }}>
              {decisionSuccess && (
                <AppAlert
                  tone="success"
                  title="Shortlist Decision Recorded"
                  onDismiss={() => setDecisionSuccess(null)}
                >
                  {decisionSuccess}
                </AppAlert>
              )}

              {decisionError && (
                <AppAlert
                  tone="danger"
                  title="Decision Rejected by Server"
                  onDismiss={() => setDecisionError(null)}
                >
                  {decisionError}
                </AppAlert>
              )}

              <div className="admin-action-row" role="radiogroup" aria-label="Shortlist decision">
                <AppButton
                  variant={selectedDecision === 'SHORTLISTED' ? 'primary' : 'secondary'}
                  size="sm"
                  leftIcon={<CheckCircle2 size={14} />}
                  disabled={isSubmittingDecision}
                  onClick={() => {
                    setSelectedDecision('SHORTLISTED');
                    setPendingConfirm(false);
                    setDecisionError(null);
                  }}
                >
                  Shortlist for Round 2
                </AppButton>
                <AppButton
                  variant={selectedDecision === 'REJECTED' ? 'danger' : 'secondary'}
                  size="sm"
                  leftIcon={<XCircle size={14} />}
                  disabled={isSubmittingDecision}
                  onClick={() => {
                    setSelectedDecision('REJECTED');
                    setPendingConfirm(false);
                    setDecisionError(null);
                  }}
                >
                  Reject / Not Shortlisted
                </AppButton>
              </div>

              <div>
                <label
                  htmlFor="shortlist-remarks"
                  style={{
                    display: 'block',
                    marginBottom: '6px',
                    fontSize: '0.84rem',
                    fontWeight: 600,
                    color: 'var(--ink-primary)',
                  }}
                >
                  Administrative Remarks (optional, max 1000 characters)
                </label>
                <textarea
                  id="shortlist-remarks"
                  className="ds-textarea"
                  rows={2}
                  maxLength={1000}
                  disabled={isSubmittingDecision}
                  placeholder="Optional committee rationale recorded in immutable audit history..."
                  value={remarks}
                  onChange={(e) => setRemarks(e.target.value)}
                />
              </div>

              {isSameAsCurrentDecision ? (
                <AppAlert tone="info" title="Current Status Matches Selection">
                  This team is already marked <strong>{review.round1Status}</strong>. Select the
                  other decision if you want to revise the existing committee status.
                </AppAlert>
              ) : pendingConfirm ? (
                <AppAlert
                  tone={selectedDecision === 'SHORTLISTED' ? 'success' : 'warning'}
                  title={`Confirm ${selectedDecision} Decision`}
                >
                  <div className="portal-stack" style={{ gap: '10px' }}>
                    <span>
                      You are recording <strong>{selectedDecision}</strong> for{' '}
                      <strong>
                        {review.teamName} ({review.teamRegistrationId})
                      </strong>{' '}
                      with team average score <strong>{review.teamAverageScore.toFixed(2)}</strong>.
                      This action is logged permanently in shortlist history.
                    </span>
                    <div className="admin-action-row">
                      <AppButton
                        variant="secondary"
                        size="sm"
                        disabled={isSubmittingDecision}
                        onClick={() => setPendingConfirm(false)}
                      >
                        Cancel
                      </AppButton>
                      <AppButton
                        variant={selectedDecision === 'SHORTLISTED' ? 'primary' : 'danger'}
                        size="sm"
                        loading={isSubmittingDecision}
                        disabled={isSubmittingDecision}
                        onClick={() => void handleConfirmDecision()}
                      >
                        {isSubmittingDecision ? 'Recording Decision...' : `Confirm ${selectedDecision}`}
                      </AppButton>
                    </div>
                  </div>
                </AppAlert>
              ) : (
                <div>
                  <AppButton
                    variant={selectedDecision === 'SHORTLISTED' ? 'primary' : 'danger'}
                    size="sm"
                    disabled={isSubmittingDecision}
                    onClick={() => setPendingConfirm(true)}
                  >
                    Proceed to Confirm {selectedDecision}
                  </AppButton>
                </div>
              )}
            </div>
          </AppCard>

          {/* Team Immutable Shortlist Audit History */}
          <AppCard
            variant="panel"
            accent="magenta"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="IMMUTABLE AUDIT TRAIL"
                title="Team Shortlist Decision History"
                headingAs="h3"
                actions={<Clock size={17} color="var(--event-magenta)" aria-hidden="true" />}
              />
            }
          >
            {history.length === 0 ? (
              <p style={{ margin: 0, fontSize: '0.88rem', color: 'var(--ink-muted)' }}>
                No manual shortlist decisions have been recorded for this team yet.
              </p>
            ) : (
              <div className="ds-table-wrap">
                <table className="ds-table">
                  <thead>
                    <tr>
                      <th>Decision</th>
                      <th>Transition</th>
                      <th>Score / Cutoff</th>
                      <th>Admin</th>
                      <th>Timestamp</th>
                      <th>Remarks</th>
                    </tr>
                  </thead>
                  <tbody>
                    {history.map((entry) => (
                      <tr key={entry.decisionId}>
                        <td>
                          <AppBadge
                            tone={HISTORY_DECISION_TONE[entry.decision] ?? 'neutral'}
                            dot
                          >
                            {entry.decision}
                          </AppBadge>
                        </td>
                        <td className="mono" style={{ fontSize: '0.8rem' }}>
                          {entry.previousStatus} → {entry.newStatus}
                        </td>
                        <td className="mono" style={{ fontSize: '0.82rem' }}>
                          {entry.referenceScore !== null ? entry.referenceScore.toFixed(2) : '—'} /{' '}
                          {entry.qualifyingThresholdSnapshot !== null
                            ? entry.qualifyingThresholdSnapshot.toFixed(2)
                            : '—'}
                        </td>
                        <td className="mono" style={{ fontSize: '0.82rem' }}>
                          {entry.decidedByAdminUsername}
                        </td>
                        <td style={{ fontSize: '0.8rem' }}>
                          {formatDateTimeDisplay(entry.decidedAt)}
                        </td>
                        <td style={{ fontSize: '0.82rem', maxWidth: '220px' }}>
                          {entry.remarks ?? '—'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </AppCard>
        </div>
      ) : null}
    </AppModal>
  );
};
