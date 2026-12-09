import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  ArrowRight,
  Award,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clock,
  Maximize2,
  Play,
  RefreshCw,
  RotateCcw,
  Send,
  ShieldAlert,
  ShieldCheck,
  Users,
} from 'lucide-react';
import { OfficialExamRulesPanel } from '../../components/participant/OfficialExamRulesPanel';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppModal,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { useExamSecurity } from '../../hooks/useExamSecurity';
import { ApiClientError } from '../../services/apiClient';
import {
  getParticipantActiveAttempt,
  getParticipantQuizInfo,
  getParticipantQuizResult,
  ParticipantQuizAttemptView,
  ParticipantQuizResult,
  ParticipantQuizSubmissionResponse,
  ParticipantQuizSummary,
  saveParticipantQuizAnswer,
  startParticipantQuizAttempt,
  submitParticipantQuizAttempt,
} from '../../services/participantPortalService';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';
import type { ExamViolationPolicy } from '../../utils/examSecurityEngine';

type SaveStatus = 'idle' | 'saving' | 'saved' | 'error';

interface QuizAvailabilityPresentation {
  label: string;
  tone: AppBadgeTone;
  reason?: string;
}

function formatCountdown(totalSeconds: number): string {
  const safe = Math.max(0, totalSeconds);
  const hours = Math.floor(safe / 3600);
  const minutes = Math.floor((safe % 3600) / 60);
  const seconds = safe % 60;
  const mm = String(minutes).padStart(2, '0');
  const ss = String(seconds).padStart(2, '0');
  if (hours > 0) {
    return `${String(hours).padStart(2, '0')}:${mm}:${ss}`;
  }
  return `${mm}:${ss}`;
}

function resolveQuizAvailability(quiz: ParticipantQuizSummary): QuizAvailabilityPresentation {
  const serverMs = new Date(quiz.serverTime).getTime();
  const openMs = new Date(quiz.openAt).getTime();
  const closeMs = new Date(quiz.closeAt).getTime();

  if (!quiz.eligible) {
    return {
      label: 'Not Eligible',
      tone: 'danger',
      reason: 'Your team is currently marked not eligible for this assessment.',
    };
  }
  if (quiz.activeAttemptId) {
    return { label: 'In Progress', tone: 'gold' };
  }
  if (quiz.attemptsUsed > 0 && !quiz.canStartNewAttempt) {
    if (quiz.attemptsUsed >= quiz.maxAttempts) {
      return { label: 'Submitted', tone: 'blue' };
    }
    return {
      label: 'Closed',
      tone: 'neutral',
      reason: 'The assessment window has closed.',
    };
  }
  if (quiz.status === 'SCHEDULED' || serverMs < openMs) {
    return {
      label: 'Upcoming',
      tone: 'gold',
      reason: 'This assessment has not opened yet.',
    };
  }
  if (quiz.status === 'OPEN' && serverMs >= openMs && serverMs < closeMs) {
    return quiz.canStartNewAttempt
      ? { label: 'Available', tone: 'success' }
      : {
          label: 'Unavailable',
          tone: 'neutral',
          reason: 'Questions are currently being finalized by the organizers.',
        };
  }
  return {
    label: 'Closed',
    tone: 'danger',
    reason: 'The assessment availability window has closed.',
  };
}

function resolveShortlistLabel(result: ParticipantQuizResult): {
  label: string;
  tone: AppBadgeTone;
} {
  if (result.shortlistedForRound2 || result.round1Status === 'SHORTLISTED') {
    return { label: 'Shortlisted for Round 2', tone: 'success' };
  }
  if (result.round1Status === 'REJECTED' || result.round1Status === 'NOT_ELIGIBLE') {
    return { label: 'Not Shortlisted', tone: 'danger' };
  }
  return { label: 'Pending Review', tone: 'gold' };
}

function describeViolationPolicy(policy: ExamViolationPolicy, maxViolations: number): string {
  const thresholdText = maxViolations > 0 ? `${maxViolations} recorded notices` : 'repeated notices';
  switch (policy) {
    case 'AUTO_SUBMIT':
      return `After ${thresholdText}, the server automatically submits your saved answers.`;
    case 'PAUSE_ON_THRESHOLD':
      return `After ${thresholdText}, interaction pauses until you re-enter fullscreen and acknowledge exam rules.`;
    case 'FLAG_FOR_REVIEW':
      return `After ${thresholdText}, your attempt is flagged for administrator review (scores are not auto-penalized).`;
    case 'WARN_ONLY':
    default:
      return 'Warnings are displayed and events are logged for organizer visibility.';
  }
}

export const ParticipantQuizPage: React.FC = () => {
  const { quizId } = useParams<{ quizId: string }>();
  const { accessToken } = useAuth();

  const [quizSummary, setQuizSummary] = useState<ParticipantQuizSummary | null>(null);
  const [attempt, setAttempt] = useState<ParticipantQuizAttemptView | null>(null);
  const [submissionReceipt, setSubmissionReceipt] =
    useState<ParticipantQuizSubmissionResponse | null>(null);
  const [quizResult, setQuizResult] = useState<ParticipantQuizResult | null>(null);

  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [isStarting, setIsStarting] = useState(false);

  const [currentIndex, setCurrentIndex] = useState(0);
  const [saveStatus, setSaveStatus] = useState<SaveStatus>('idle');
  const [saveError, setSaveError] = useState<string | null>(null);
  const [pendingRetry, setPendingRetry] = useState<{
    questionId: string;
    selectedOptionId: string | null;
  } | null>(null);

  const [confirmSubmitOpen, setConfirmSubmitOpen] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [rulesAcknowledged, setRulesAcknowledged] = useState(false);
  const [paletteExpandedMobile, setPaletteExpandedMobile] = useState(false);

  const [remainingSeconds, setRemainingSeconds] = useState<number | null>(null);
  const clockOffsetMsRef = useRef<number>(0);
  const autoSubmitTriggeredRef = useRef<boolean>(false);
  const examContainerRef = useRef<HTMLDivElement | null>(null);

  const syncServerClock = useCallback((serverIso: string | null | undefined) => {
    if (!serverIso) return;
    const serverMs = new Date(serverIso).getTime();
    if (!Number.isNaN(serverMs)) {
      clockOffsetMsRef.current = serverMs - Date.now();
    }
  }, []);

  const exitFullscreenSafely = useCallback(async () => {
    if (typeof document !== 'undefined' && document.fullscreenElement) {
      try {
        await document.exitFullscreen();
      } catch {
        // Ignore browser exit errors
      }
    }
  }, []);

  const loadWorkspace = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken || !quizId) {
        setIsLoading(false);
        return;
      }

      setIsLoading(true);
      setLoadError(null);
      setActionError(null);

      try {
        const summary = await getParticipantQuizInfo(quizId, accessToken, signal);
        syncServerClock(summary.serverTime);
        setQuizSummary(summary);

        if (summary.activeAttemptId) {
          const active = await getParticipantActiveAttempt(quizId, accessToken, signal);
          syncServerClock(active.serverTime);
          setAttempt(active);
          setCurrentIndex((prev) =>
            active.questions.length === 0
              ? 0
              : Math.min(prev, active.questions.length - 1)
          );
          setSubmissionReceipt(null);
          setQuizResult(null);
          autoSubmitTriggeredRef.current = false;
        } else {
          setAttempt(null);
          if (summary.attemptsUsed > 0) {
            try {
              const result = await getParticipantQuizResult(quizId, accessToken, signal);
              setQuizResult(result);
            } catch {
              // Do not fail workspace load if result lookup is temporarily unavailable
            }
          } else {
            setQuizResult(null);
          }
        }
      } catch (err) {
        if (signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        setLoadError(
          err instanceof ApiClientError && err.status === 404
            ? 'This assessment is not currently available.'
            : 'Unable to load assessment details. Please try again.'
        );
      } finally {
        if (!signal?.aborted) {
          setIsLoading(false);
        }
      }
    },
    [accessToken, quizId, syncServerClock]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadWorkspace(controller.signal);
    return () => controller.abort();
  }, [loadWorkspace]);

  const examActive = Boolean(attempt && attempt.status === 'IN_PROGRESS');

  const securityPolicy = useMemo(
    () => ({
      fullscreenRequired: attempt?.fullscreenRequired ?? quizSummary?.fullscreenRequired ?? true,
      tabSwitchWarningsEnabled:
        attempt?.tabSwitchWarningsEnabled ?? quizSummary?.tabSwitchWarningsEnabled ?? true,
      maxPermittedViolations:
        attempt?.maxPermittedViolations ?? quizSummary?.maxPermittedViolations ?? 5,
      violationResponsePolicy:
        attempt?.violationResponsePolicy ??
        quizSummary?.violationResponsePolicy ??
        ('FLAG_FOR_REVIEW' as ExamViolationPolicy),
    }),
    [attempt, quizSummary]
  );

  const initialSecurityCounts = useMemo(
    () =>
      attempt
        ? {
            violationCount: attempt.violationCount,
            tabSwitchCount: attempt.tabSwitchCount,
            fullscreenExitCount: attempt.fullscreenExitCount,
            flaggedForReview: attempt.flaggedForReview,
          }
        : undefined,
    [attempt]
  );

  const {
    isFullscreen,
    fullscreenBlocking,
    pausedByPolicy,
    violationCount,
    flaggedForReview,
    warningBanner,
    dismissWarningBanner,
    enterFullscreen,
    acknowledgePauseAndContinue,
  } = useExamSecurity({
    quizId,
    attemptId: attempt?.attemptId ?? null,
    accessToken,
    examActive,
    policy: securityPolicy,
    initialCounts: initialSecurityCounts,
    examContainerRef,
    onAutoSubmittedByPolicy: () => {
      void exitFullscreenSafely();
      void loadWorkspace();
    },
    onAttemptExpiredDuringEvent: () => {
      void exitFullscreenSafely();
      void loadWorkspace();
    },
  });

  const performSubmit = useCallback(
    async (isAuto: boolean) => {
      if (!accessToken || !quizId || !attempt || isSubmitting) return;
      setIsSubmitting(true);
      setActionError(null);

      try {
        const receipt = await submitParticipantQuizAttempt(quizId, attempt.attemptId, accessToken);
        setConfirmSubmitOpen(false);
        setSubmissionReceipt(receipt);
        setAttempt(null);
        await exitFullscreenSafely();

        const [refreshedSummary, refreshedResult] = await Promise.all([
          getParticipantQuizInfo(quizId, accessToken).catch(() => null),
          getParticipantQuizResult(quizId, accessToken).catch(() => null),
        ]);
        if (refreshedSummary) {
          syncServerClock(refreshedSummary.serverTime);
          setQuizSummary(refreshedSummary);
        }
        if (refreshedResult) {
          setQuizResult(refreshedResult);
        }
      } catch (err) {
        if (err instanceof ApiClientError && err.status === 409) {
          await exitFullscreenSafely();
          await loadWorkspace();
          return;
        }
        if (!isAuto) {
          setConfirmSubmitOpen(false);
        }
        setActionError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to submit your attempt right now. Please try again.'
        );
      } finally {
        setIsSubmitting(false);
      }
    },
    [accessToken, attempt, exitFullscreenSafely, isSubmitting, loadWorkspace, quizId, syncServerClock]
  );

  // Server-authoritative countdown timer (preserves server deadline across fullscreen exit & refresh)
  useEffect(() => {
    if (!attempt || attempt.status !== 'IN_PROGRESS') {
      setRemainingSeconds(null);
      return;
    }

    const deadlineMs = new Date(attempt.deadlineAt).getTime();
    if (Number.isNaN(deadlineMs)) {
      setRemainingSeconds(null);
      return;
    }

    const computeRemaining = () => {
      const estimatedServerNowMs = Date.now() + clockOffsetMsRef.current;
      return Math.max(0, Math.floor((deadlineMs - estimatedServerNowMs) / 1000));
    };

    const initialRemaining = computeRemaining();
    setRemainingSeconds(initialRemaining);
    if (initialRemaining <= 0 && !autoSubmitTriggeredRef.current) {
      autoSubmitTriggeredRef.current = true;
      void performSubmit(true);
      return;
    }

    const intervalId = window.setInterval(() => {
      const next = computeRemaining();
      setRemainingSeconds(next);
      if (next <= 0 && !autoSubmitTriggeredRef.current) {
        autoSubmitTriggeredRef.current = true;
        window.clearInterval(intervalId);
        void performSubmit(true);
      }
    }, 1000);

    return () => window.clearInterval(intervalId);
  }, [attempt, performSubmit]);

  const handleStartOrResume = async () => {
    if (!accessToken || !quizId || !quizSummary || isStarting) return;
    setIsStarting(true);
    setActionError(null);

    try {
      const targetRoot = document.documentElement;
      if (quizSummary.fullscreenRequired && !document.fullscreenElement) {
        let entered = false;
        try {
          if (typeof targetRoot.requestFullscreen === 'function') {
            await targetRoot.requestFullscreen();
            entered = Boolean(document.fullscreenElement);
          }
        } catch {
          entered = false;
        }

        if (!entered) {
          setActionError(
            'Fullscreen mode is required for this examination. Please allow fullscreen in your browser and try again.'
          );
          setIsStarting(false);
          return;
        }
      }

      const view = quizSummary.activeAttemptId
        ? await getParticipantActiveAttempt(quizId, accessToken)
        : await startParticipantQuizAttempt(quizId, accessToken);

      syncServerClock(view.serverTime);
      setAttempt(view);
      setSubmissionReceipt(null);
      setQuizResult(null);
      setCurrentIndex(0);
      setSaveStatus('idle');
      setSaveError(null);
      setPendingRetry(null);
      autoSubmitTriggeredRef.current = false;
    } catch (err) {
      await exitFullscreenSafely();
      if (err instanceof ApiClientError && err.status === 409) {
        await loadWorkspace();
      } else {
        setActionError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to start the quiz right now. Please try again.'
        );
      }
    } finally {
      setIsStarting(false);
    }
  };

  const handleSaveOption = useCallback(
    async (questionId: string, selectedOptionId: string | null) => {
      if (!accessToken || !quizId || !attempt) return;

      setSaveStatus('saving');
      setSaveError(null);
      setPendingRetry(null);

      setAttempt((prev) => {
        if (!prev) return prev;
        const updatedQuestions = prev.questions.map((q) =>
          q.questionId === questionId ? { ...q, selectedOptionId } : q
        );
        const answeredCount = updatedQuestions.filter((q) => q.selectedOptionId !== null).length;
        return { ...prev, questions: updatedQuestions, answeredCount };
      });

      try {
        const saved = await saveParticipantQuizAnswer(
          quizId,
          attempt.attemptId,
          { questionId, selectedOptionId },
          accessToken
        );
        syncServerClock(saved.savedAt);
        setAttempt((prev) => {
          if (!prev) return prev;
          return {
            ...prev,
            answeredCount: saved.answeredCount,
            deadlineAt: saved.deadlineAt,
          };
        });
        setSaveStatus('saved');
      } catch (err) {
        if (err instanceof ApiClientError && err.status === 409) {
          setActionError(err.message);
          await exitFullscreenSafely();
          await loadWorkspace();
          return;
        }
        setSaveStatus('error');
        setSaveError(
          err instanceof ApiClientError
            ? `${err.message} Please retry saving.`
            : 'Unable to save this answer due to a connection issue. Please retry.'
        );
        setPendingRetry({ questionId, selectedOptionId });
      }
    },
    [accessToken, attempt, exitFullscreenSafely, loadWorkspace, quizId, syncServerClock]
  );

  const currentQuestion = useMemo(() => {
    if (!attempt || attempt.questions.length === 0) return null;
    return attempt.questions[Math.min(currentIndex, attempt.questions.length - 1)] ?? null;
  }, [attempt, currentIndex]);

  const unansweredCount = useMemo(() => {
    if (!attempt) return 0;
    return Math.max(0, attempt.totalQuestions - attempt.answeredCount);
  }, [attempt]);

  // Accessible keyboard navigation (ArrowLeft/ArrowRight, number keys 1-4)
  useEffect(() => {
    if (
      !examActive ||
      !currentQuestion ||
      fullscreenBlocking ||
      pausedByPolicy ||
      confirmSubmitOpen ||
      isSubmitting
    ) {
      return;
    }

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.ctrlKey || event.metaKey || event.altKey) return;
      const target = event.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === 'INPUT' ||
          target.tagName === 'TEXTAREA' ||
          target.tagName === 'SELECT')
      ) {
        return;
      }

      if (event.key === 'ArrowLeft') {
        event.preventDefault();
        setCurrentIndex((idx) => Math.max(0, idx - 1));
      } else if (event.key === 'ArrowRight' && attempt) {
        event.preventDefault();
        setCurrentIndex((idx) => Math.min(attempt.questions.length - 1, idx + 1));
      } else if (['1', '2', '3', '4'].includes(event.key)) {
        const optionIndex = Number(event.key) - 1;
        const chosen = currentQuestion.options[optionIndex];
        if (chosen) {
          event.preventDefault();
          void handleSaveOption(currentQuestion.questionId, chosen.id);
        }
      }
    };

    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [
    attempt,
    confirmSubmitOpen,
    currentQuestion,
    examActive,
    fullscreenBlocking,
    handleSaveOption,
    isSubmitting,
    pausedByPolicy,
  ]);

  if (isLoading) {
    return (
      <AppCard variant="surface" accent="blue" padding="lg">
        <div
          role="status"
          aria-live="polite"
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '10px',
            color: 'var(--ink-secondary)',
            fontSize: '0.94rem',
          }}
        >
          <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
          <span>Loading Round 1 assessment workspace...</span>
        </div>
      </AppCard>
    );
  }

  if (loadError || !quizSummary) {
    return (
      <div className="portal-stack">
        <AppCard variant="surface" accent="amber" padding="lg">
          <AppAlert tone="danger" title="Assessment Unavailable">
            {loadError ?? 'Unable to locate this assessment.'}
          </AppAlert>
          <div className="admin-action-row" style={{ marginTop: '18px' }}>
            <Link to="/participant/rounds" className="btn-secondary btn-sm ds-btn ds-focusable">
              <ArrowLeft size={14} />
              <span>Back to Competition Rounds</span>
            </Link>
            <AppButton variant="primary" size="sm" onClick={() => void loadWorkspace()}>
              Retry
            </AppButton>
          </div>
        </AppCard>
      </div>
    );
  }

  // Active Quiz Examination Mode
  if (attempt && attempt.status === 'IN_PROGRESS' && currentQuestion) {
    const timerToneClass =
      remainingSeconds !== null && remainingSeconds <= 60
        ? 'danger'
        : remainingSeconds !== null && remainingSeconds <= 300
          ? 'warning'
          : '';

    const requiresGate = fullscreenBlocking || pausedByPolicy;

    return (
      <div
        ref={examContainerRef}
        className="exam-surface-fullscreen"
      >
        <div className="exam-shell-wrap">
        <div className="quiz-topbar-sticky">
          <div className="exam-topbar-brand">
            <div className="admin-topbar-eyebrow">
              ROUND 1 EXAM · ATTEMPT {attempt.attemptNumber} OF {quizSummary.maxAttempts}
            </div>
            <h1
              style={{
                margin: '2px 0 0',
                fontFamily: 'var(--font-display)',
                fontSize: '1.08rem',
                fontWeight: 700,
                color: 'var(--ink-primary)',
                overflow: 'hidden',
                textOverflow: 'ellipsis',
                whiteSpace: 'nowrap',
              }}
            >
              {attempt.quizTitle}
            </h1>
          </div>

          <div className="exam-topbar-controls">
            <AppBadge
              tone={
                flaggedForReview
                  ? 'danger'
                  : isFullscreen
                    ? 'success'
                    : securityPolicy.fullscreenRequired
                      ? 'gold'
                      : 'neutral'
              }
              icon={<ShieldCheck size={12} />}
            >
              {isFullscreen ? 'Fullscreen' : 'Windowed'}
              {securityPolicy.maxPermittedViolations > 0
                ? ` · ${violationCount}/${securityPolicy.maxPermittedViolations}`
                : violationCount > 0
                  ? ` · ${violationCount}`
                  : ''}
            </AppBadge>

            <AppBadge tone={saveStatus === 'error' ? 'danger' : saveStatus === 'saving' ? 'gold' : 'blue'}>
              {saveStatus === 'saving'
                ? 'Saving...'
                : saveStatus === 'saved'
                  ? 'Saved'
                  : saveStatus === 'error'
                    ? 'Save failed'
                    : `${attempt.answeredCount}/${attempt.totalQuestions} Answered`}
            </AppBadge>

            <div className={`quiz-timer-chip ${timerToneClass}`} role="timer" aria-live="off">
              <Clock size={15} aria-hidden="true" />
              <span>
                {remainingSeconds !== null ? formatCountdown(remainingSeconds) : '--:--'}
              </span>
            </div>

            <AppButton
              variant="primary"
              size="sm"
              leftIcon={<Send size={14} />}
              disabled={isSubmitting || requiresGate}
              onClick={() => setConfirmSubmitOpen(true)}
            >
              Submit
            </AppButton>
          </div>
        </div>

        {warningBanner && (
          <AppAlert
            tone={warningBanner.severity === 'ALERT' ? 'danger' : 'warning'}
            title={
              warningBanner.severity === 'ALERT'
                ? 'Examination Security Alert'
                : 'Examination Security Warning'
            }
            onDismiss={dismissWarningBanner}
          >
            {warningBanner.message}
          </AppAlert>
        )}

        {actionError && (
          <AppAlert tone="danger" title="Submission Notice" onDismiss={() => setActionError(null)}>
            {actionError}
          </AppAlert>
        )}

        {saveError && (
          <AppAlert tone="danger" title="Answer Not Saved">
            <div
              style={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '12px',
              }}
            >
              <span>{saveError}</span>
              {pendingRetry && (
                <AppButton
                  variant="secondary"
                  size="sm"
                  onClick={() =>
                    void handleSaveOption(pendingRetry.questionId, pendingRetry.selectedOptionId)
                  }
                >
                  Retry Save
                </AppButton>
              )}
            </div>
          </AppAlert>
        )}

        <div className="quiz-workspace-grid">
          <AppCard
            variant="surface"
            accent="blue"
            padding="lg"
            className="exam-question-protected"
          >
            <div
              style={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '10px',
                paddingBottom: '14px',
                borderBottom: '1px solid var(--border-light)',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                <AppBadge tone="blue">
                  Question {currentIndex + 1} of {attempt.totalQuestions}
                </AppBadge>
                {currentQuestion.category && (
                  <AppBadge tone="neutral">{currentQuestion.category}</AppBadge>
                )}
              </div>

              <div
                style={{
                  fontFamily: 'var(--font-mono)',
                  fontSize: '0.78rem',
                  color: 'var(--ink-secondary)',
                }}
              >
                +{currentQuestion.marks} marks
                {currentQuestion.negativeMarks > 0
                  ? ` · -${currentQuestion.negativeMarks} wrong`
                  : ' · No negative marks'}
              </div>
            </div>

            <div style={{ marginTop: '18px', marginBottom: '20px' }}>
              <p
                style={{
                  margin: 0,
                  fontSize: '1.05rem',
                  fontWeight: 600,
                  lineHeight: 1.65,
                  color: 'var(--ink-primary)',
                  whiteSpace: 'pre-wrap',
                }}
              >
                {currentQuestion.questionText}
              </p>
            </div>

            <div className="quiz-option-list" role="radiogroup" aria-label="Answer options">
              {currentQuestion.options.map((option, optionIdx) => {
                const isSelected = currentQuestion.selectedOptionId === option.id;
                const displayLetter = String.fromCharCode(65 + optionIdx);
                return (
                  <button
                    key={option.id}
                    type="button"
                    role="radio"
                    aria-checked={isSelected}
                    disabled={isSubmitting || requiresGate}
                    onClick={() => void handleSaveOption(currentQuestion.questionId, option.id)}
                    className={`quiz-option-card ds-focusable ${isSelected ? 'selected' : ''}`}
                  >
                    <span className="quiz-option-letter">{displayLetter}</span>
                    <span style={{ fontSize: '0.95rem', lineHeight: 1.5 }}>{option.optionText}</span>
                  </button>
                );
              })}
            </div>

            <div
              style={{
                marginTop: '24px',
                paddingTop: '16px',
                borderTop: '1px solid var(--border-light)',
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '12px',
              }}
            >
              <div className="admin-action-row">
                <AppButton
                  variant="secondary"
                  size="sm"
                  leftIcon={<ArrowLeft size={14} />}
                  disabled={currentIndex === 0 || requiresGate}
                  onClick={() => setCurrentIndex((idx) => Math.max(0, idx - 1))}
                >
                  Previous
                </AppButton>

                {currentQuestion.selectedOptionId && (
                  <AppButton
                    variant="secondary"
                    size="sm"
                    leftIcon={<RotateCcw size={13} />}
                    disabled={isSubmitting || requiresGate}
                    onClick={() => void handleSaveOption(currentQuestion.questionId, null)}
                  >
                    Clear Selection
                  </AppButton>
                )}
              </div>

              <div className="admin-action-row">
                {currentIndex < attempt.questions.length - 1 ? (
                  <AppButton
                    variant="primary"
                    size="sm"
                    disabled={requiresGate}
                    rightIcon={<ArrowRight size={14} />}
                    onClick={() =>
                      setCurrentIndex((idx) => Math.min(attempt.questions.length - 1, idx + 1))
                    }
                  >
                    Next Question
                  </AppButton>
                ) : (
                  <AppButton
                    variant="primary"
                    size="sm"
                    disabled={requiresGate}
                    leftIcon={<Send size={14} />}
                    onClick={() => setConfirmSubmitOpen(true)}
                  >
                    Review & Submit
                  </AppButton>
                )}
              </div>
            </div>
          </AppCard>

          <div className="quiz-palette-sidebar">
            <AppCard
              variant="surface"
              accent="amber"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="NAVIGATOR"
                  title="Question Palette"
                  subtitle={`${attempt.answeredCount} answered · ${unansweredCount} remaining`}
                  headingAs="h2"
                />
              }
            >
              <button
                type="button"
                className="exam-palette-mobile-toggle ds-focusable"
                aria-expanded={paletteExpandedMobile}
                onClick={() => setPaletteExpandedMobile((prev) => !prev)}
              >
                <span>
                  Question {currentIndex + 1} of {attempt.totalQuestions} ({attempt.answeredCount}{' '}
                  answered)
                </span>
                {paletteExpandedMobile ? <ChevronUp size={16} /> : <ChevronDown size={16} />}
              </button>

              <div
                className={`exam-palette-body ${paletteExpandedMobile ? '' : 'collapsed'}`}
                style={{ marginTop: '10px' }}
              >
                <div className="quiz-palette-grid" aria-label="Question navigation">
                  {attempt.questions.map((q, idx) => {
                    const isCurrent = idx === currentIndex;
                    const isAnswered = q.selectedOptionId !== null;
                    return (
                      <button
                        key={q.questionId}
                        type="button"
                        disabled={requiresGate}
                        aria-label={`Question ${idx + 1}${isAnswered ? ' (answered)' : ' (unanswered)'}`}
                        aria-current={isCurrent ? 'step' : undefined}
                        onClick={() => {
                          setCurrentIndex(idx);
                          setPaletteExpandedMobile(false);
                        }}
                        className={[
                          'quiz-palette-btn ds-focusable',
                          isCurrent ? 'current' : isAnswered ? 'answered' : '',
                        ]
                          .filter(Boolean)
                          .join(' ')}
                      >
                        {idx + 1}
                      </button>
                    );
                  })}
                </div>

                <div
                  style={{
                    marginTop: '14px',
                    display: 'grid',
                    gap: '6px',
                    fontSize: '0.78rem',
                    color: 'var(--ink-secondary)',
                  }}
                >
                  <div>
                    <AppBadge tone="blue">Solid Blue</AppBadge> Current question
                  </div>
                  <div>
                    <AppBadge tone="success">Green</AppBadge> Saved answer
                  </div>
                  <div>
                    <AppBadge tone="neutral">White</AppBadge> Unanswered
                  </div>
                  <div style={{ marginTop: '4px', color: 'var(--ink-muted)' }}>
                    Tip: Use ← / → arrow keys to move and keys 1–4 to pick an option.
                  </div>
                </div>
              </div>
            </AppCard>
          </div>
        </div>
        </div>

        {requiresGate && (
          <div className="exam-security-gate-overlay" role="dialog" aria-modal="true" aria-labelledby="exam-gate-title">
            <AppCard variant="surface" accent="amber" padding="lg" style={{ maxWidth: '520px', width: '100%' }}>
              <AppSectionHeader
                eyebrow="EXAMINATION SECURITY GATE"
                title={pausedByPolicy ? 'Examination Paused — Action Required' : 'Fullscreen Mode Required'}
                headingAs="h2"
                actions={<ShieldAlert size={22} color="var(--ds-danger)" aria-hidden="true" />}
              />
              <div className="portal-stack" style={{ gap: '14px', marginTop: '14px' }}>
                <p id="exam-gate-title" style={{ margin: 0, fontSize: '0.92rem', lineHeight: 1.6, color: 'var(--ink-secondary)' }}>
                  {pausedByPolicy
                    ? 'Your attempt reached the configured security warning threshold. Keep your browser in fullscreen and remain on this examination tab to continue.'
                    : 'This examination requires fullscreen mode. Your server timer continues running during fullscreen exit and your saved answers remain intact.'}
                </p>

                <AppSpecTable
                  rows={[
                    {
                      label: 'Server Time Remaining',
                      value: remainingSeconds !== null ? formatCountdown(remainingSeconds) : '--:--',
                      mono: true,
                    },
                    {
                      label: 'Recorded Notices',
                      value:
                        securityPolicy.maxPermittedViolations > 0
                          ? `${violationCount} of ${securityPolicy.maxPermittedViolations}`
                          : String(violationCount),
                      mono: true,
                    },
                  ]}
                />

                <div className="admin-action-row" style={{ justifyContent: 'flex-end' }}>
                  <AppButton
                    variant="primary"
                    size="sm"
                    leftIcon={<Maximize2 size={14} />}
                    onClick={() => {
                      if (pausedByPolicy) {
                        void acknowledgePauseAndContinue();
                      } else {
                        void enterFullscreen();
                      }
                    }}
                  >
                    {pausedByPolicy
                      ? 'Acknowledge Rules & Resume Fullscreen'
                      : 'Re-Enter Fullscreen to Continue'}
                  </AppButton>
                </div>
              </div>
            </AppCard>
          </div>
        )}

        <AppModal
          open={confirmSubmitOpen}
          onClose={() => {
            if (!isSubmitting) setConfirmSubmitOpen(false);
          }}
          closeOnBackdrop={!isSubmitting}
          maxWidth={500}
          eyebrow="FINAL SUBMISSION"
          title="Submit Round 1 Assessment?"
          footer={
            <>
              <AppButton
                variant="secondary"
                disabled={isSubmitting}
                onClick={() => setConfirmSubmitOpen(false)}
              >
                Continue Reviewing
              </AppButton>
              <AppButton
                variant="primary"
                loading={isSubmitting}
                disabled={isSubmitting}
                leftIcon={<Send size={14} />}
                onClick={() => void performSubmit(false)}
              >
                {isSubmitting ? 'Submitting...' : 'Confirm Final Submit'}
              </AppButton>
            </>
          }
        >
          <div className="portal-stack" style={{ gap: '14px' }}>
            {unansweredCount > 0 ? (
              <AppAlert tone="warning" title={`${unansweredCount} Unanswered Question${unansweredCount === 1 ? '' : 's'}`}>
                You still have {unansweredCount} unanswered question
                {unansweredCount === 1 ? '' : 's'}. Once submitted, your answers cannot be modified.
              </AppAlert>
            ) : (
              <AppAlert tone="success" title="All Questions Answered">
                All {attempt.totalQuestions} questions have saved selections. Confirm to submit your
                assessment for grading.
              </AppAlert>
            )}

            <AppSpecTable
              rows={[
                { label: 'Answered Questions', value: `${attempt.answeredCount} of ${attempt.totalQuestions}` },
                { label: 'Unanswered Questions', value: String(unansweredCount) },
                {
                  label: 'Remaining Time',
                  value: remainingSeconds !== null ? formatCountdown(remainingSeconds) : '—',
                  mono: true,
                },
              ]}
            />
          </div>
        </AppModal>
      </div>
    );
  }

  // Completed / Pre-Start / Security Briefing State
  const availability = resolveQuizAvailability(quizSummary);
  const shortlistBadge = quizResult ? resolveShortlistLabel(quizResult) : null;

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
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
            onClick={() => void loadWorkspace()}
          >
            Refresh
          </AppButton>
        </div>

        <AppSectionHeader
          eyebrow={`${quizSummary.phaseTitle} · ROUND 1 ASSESSMENT`}
          title={quizSummary.title}
          subtitle={quizSummary.description ?? undefined}
          headingAs="h1"
          actions={
            <AppBadge tone={availability.tone} dot>
              {availability.label}
            </AppBadge>
          }
        />

        {actionError && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert tone="danger" title="Action Could Not Be Completed" onDismiss={() => setActionError(null)}>
              {actionError}
            </AppAlert>
          </div>
        )}

        {submissionReceipt && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert
              tone={submissionReceipt.autoSubmitted ? 'warning' : 'success'}
              title={
                submissionReceipt.autoSubmitted
                  ? 'Attempt Automatically Submitted'
                  : 'Assessment Submitted Successfully'
              }
            >
              Attempt #{submissionReceipt.attemptNumber} recorded{' '}
              {submissionReceipt.answeredCount} of {submissionReceipt.totalQuestions} answered
              questions
              {submissionReceipt.submittedAt
                ? ` at ${formatDateTimeDisplay(submissionReceipt.submittedAt)}`
                : ''}
              .
            </AppAlert>
          </div>
        )}

        <div className="portal-grid-2" style={{ marginTop: '22px' }}>
          <AppCard
            variant="panel"
            accent="amber"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="ASSESSMENT DETAILS"
                title="Rules & Window"
                headingAs="h2"
              />
            }
          >
            <AppSpecTable
              rows={[
                { label: 'Duration', value: `${quizSummary.durationMinutes} minutes` },
                { label: 'Questions', value: `${quizSummary.questionCount} MCQs` },
                { label: 'Total Marks', value: String(quizSummary.totalMarks) },
                {
                  label: 'Negative Marking',
                  value: quizSummary.negativeMarkingEnabled
                    ? `Enabled (default -${quizSummary.defaultNegativeMarks} per wrong answer)`
                    : 'No negative marking',
                },
                {
                  label: 'Unanswered Questions',
                  value: quizSummary.zeroForUnanswered ? 'Zero marks (no deduction)' : 'Standard rule',
                },
                { label: 'Opens At', value: formatDateTimeDisplay(quizSummary.openAt) },
                { label: 'Closes At', value: formatDateTimeDisplay(quizSummary.closeAt) },
                {
                  label: 'Attempts Used',
                  value: `${quizSummary.attemptsUsed} of ${quizSummary.maxAttempts}`,
                },
              ]}
            />
          </AppCard>

          <AppCard
            variant="panel"
            accent="blue"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="EXAMINATION BRIEFING"
                title="Security Rules & Policy"
                headingAs="h2"
                actions={<ShieldCheck size={18} color="var(--brand-blue)" aria-hidden="true" />}
              />
            }
          >
            <div className="portal-stack" style={{ gap: '14px' }}>
              {quizSummary.instructions && (
                <p
                  style={{
                    margin: 0,
                    fontSize: '0.9rem',
                    lineHeight: 1.6,
                    color: 'var(--ink-secondary)',
                    whiteSpace: 'pre-wrap',
                  }}
                >
                  {quizSummary.instructions}
                </p>
              )}

              <AppSpecTable
                rows={[
                  {
                    label: 'Fullscreen Mode',
                    value: quizSummary.fullscreenRequired
                      ? 'Required before start and throughout exam'
                      : 'Recommended',
                  },
                  {
                    label: 'Tab & Focus Warnings',
                    value: quizSummary.tabSwitchWarningsEnabled
                      ? 'Recorded and monitored for administrative review'
                      : 'Advisory logging only',
                  },
                  {
                    label: 'Violation Policy',
                    value: describeViolationPolicy(
                      quizSummary.violationResponsePolicy,
                      quizSummary.maxPermittedViolations
                    ),
                  },
                ]}
              />

              {(quizSummary.activeAttemptId || quizSummary.canStartNewAttempt) && (
                <OfficialExamRulesPanel
                  acknowledged={rulesAcknowledged}
                  onAcknowledgeChange={setRulesAcknowledged}
                  disabled={isStarting}
                />
              )}

              {quizSummary.activeAttemptId ? (
                <div className="portal-stack" style={{ gap: '12px' }}>
                  <AppAlert tone="warning" title="Attempt In Progress">
                    You have an active attempt ending at{' '}
                    {formatDateTimeDisplay(quizSummary.activeAttemptDeadlineAt)}. Your timer continues
                    on the server and your saved answers remain intact.
                  </AppAlert>
                  <AppButton
                    variant="primary"
                    loading={isStarting}
                    disabled={isStarting || !rulesAcknowledged}
                    leftIcon={quizSummary.fullscreenRequired ? <Maximize2 size={15} /> : <Play size={15} />}
                    onClick={() => void handleStartOrResume()}
                  >
                    {isStarting
                      ? 'Resuming Attempt...'
                      : quizSummary.fullscreenRequired
                        ? 'Re-Enter Fullscreen & Resume Quiz'
                        : 'Resume Quiz'}
                  </AppButton>
                </div>
              ) : quizSummary.canStartNewAttempt ? (
                <div className="portal-stack" style={{ gap: '12px' }}>
                  <AppAlert tone="info" title="Server Timer Notice">
                    Your attempt timer begins when you start and cannot exceed the quiz closing time (
                    {formatDateTimeDisplay(quizSummary.closeAt)}).
                  </AppAlert>
                  <AppButton
                    variant="primary"
                    loading={isStarting}
                    disabled={isStarting || !rulesAcknowledged}
                    leftIcon={quizSummary.fullscreenRequired ? <Maximize2 size={15} /> : <Play size={15} />}
                    onClick={() => void handleStartOrResume()}
                  >
                    {isStarting
                      ? 'Starting Attempt...'
                      : quizSummary.fullscreenRequired
                        ? 'Enter Fullscreen & Start Quiz'
                        : 'Start Quiz'}
                  </AppButton>
                </div>
              ) : (
                <AppAlert
                  tone={!quizSummary.eligible ? 'danger' : 'info'}
                  title={availability.label}
                >
                  {availability.reason ??
                    (quizSummary.attemptsUsed >= quizSummary.maxAttempts
                      ? 'You have completed the maximum permitted attempts for this assessment.'
                      : 'Starting a new attempt is not available at this time.')}
                </AppAlert>
              )}
            </div>
          </AppCard>
        </div>
      </AppCard>

      {quizResult && (
        <AppCard
          variant="surface"
          accent="magenta"
          padding="lg"
          header={
            <AppSectionHeader
              eyebrow="EVALUATION & TEAM SUMMARY"
              title="Individual & Team Results"
              subtitle="Scores and team standings follow the official competition calculation and release rules."
              headingAs="h2"
              actions={
                <AppBadge tone={quizResult.resultsAvailable ? 'success' : 'gold'} dot>
                  {quizResult.resultsAvailable ? 'Results Released' : 'Pending Publication'}
                </AppBadge>
              }
            />
          }
        >
          {!quizResult.resultsAvailable ? (
            <AppAlert tone="info" title="Results Not Yet Published">
              {quizResult.hasCompletedAttempt
                ? 'Your submission has been recorded securely. Individual and team scores will become visible here once results are released by the competition organizers.'
                : 'Scores for this quiz are not currently published.'}
            </AppAlert>
          ) : (
            <div className="portal-grid-2">
              <AppCard
                variant="panel"
                accent="blue"
                padding="md"
                header={
                  <AppSectionHeader
                    eyebrow="YOUR PERFORMANCE"
                    title="Individual Assessment Result"
                    headingAs="h3"
                    actions={<CheckCircle2 size={18} color="var(--brand-blue)" aria-hidden="true" />}
                  />
                }
              >
                <AppSpecTable
                  rows={[
                    {
                      label: 'Attempt Status',
                      value: quizResult.latestAttemptStatus ?? 'Not Attempted',
                    },
                    {
                      label: 'Attempts Used',
                      value: `${quizResult.attemptsUsed} of ${quizResult.maxAttempts}`,
                    },
                    {
                      label: 'Highest Individual Score',
                      value:
                        quizResult.individualScore !== null && quizResult.maxPossibleScore !== null
                          ? `${quizResult.individualScore} / ${quizResult.maxPossibleScore}`
                          : 'Not Attempted',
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
                    eyebrow="TEAM STANDING"
                    title="Team Performance & Shortlisting"
                    headingAs="h3"
                    actions={<Users size={18} color="var(--event-amber)" aria-hidden="true" />}
                  />
                }
              >
                <AppSpecTable
                  rows={[
                    {
                      label: 'Team Average Score',
                      value:
                        quizResult.teamAverageScore !== null
                          ? String(quizResult.teamAverageScore)
                          : 'Pending Calculation',
                      mono: true,
                    },
                    {
                      label: 'Team Score Sum',
                      value:
                        quizResult.totalScoreSum !== null
                          ? String(quizResult.totalScoreSum)
                          : '—',
                      mono: true,
                    },
                    {
                      label: 'Team Participation',
                      value:
                        quizResult.totalRegisteredMembers !== null
                          ? `${quizResult.completedAttemptsCount ?? 0} of ${
                              quizResult.totalRegisteredMembers
                            } members completed (${quizResult.absentMembersCount ?? 0} absent / 0 score)`
                          : '—',
                    },
                    {
                      label: 'Qualifying Mark',
                      value:
                        quizResult.qualifyingMark !== null
                          ? String(quizResult.qualifyingMark)
                          : '—',
                      mono: true,
                    },
                    {
                      label: 'Threshold Status',
                      value:
                        quizResult.meetsQualifyingMark === null
                          ? 'Pending'
                          : quizResult.meetsQualifyingMark
                            ? 'Meets Qualifying Mark'
                            : 'Below Qualifying Mark',
                    },
                    {
                      label: 'Round 2 Shortlist Decision',
                      value: shortlistBadge ? (
                        <AppBadge tone={shortlistBadge.tone} dot>
                          {shortlistBadge.label}
                        </AppBadge>
                      ) : (
                        'Pending Review'
                      ),
                    },
                  ]}
                />

                <p
                  style={{
                    margin: '12px 0 0',
                    fontSize: '0.8rem',
                    color: 'var(--ink-muted)',
                    lineHeight: 1.5,
                  }}
                >
                  <Award size={13} style={{ verticalAlign: 'text-bottom', marginRight: '5px' }} />
                  Team average divides total member best scores by total registered team size (absent
                  members count as 0). Final Round 2 shortlisting is confirmed manually by the
                  admin review panel.
                </p>
              </AppCard>
            </div>
          )}
        </AppCard>
      )}

      {quizSummary.attemptsUsed > 0 && !quizResult && !actionError && (
        <AppAlert tone="info" title="Attempt Recorded">
          You have used {quizSummary.attemptsUsed} of {quizSummary.maxAttempts} attempts. Refresh
          after results are published to view your score summary.
        </AppAlert>
      )}
    </div>
  );
};

export default ParticipantQuizPage;
