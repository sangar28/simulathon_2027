import { useCallback, useEffect, useRef, useState } from 'react';
import {
  ClientExamSecurityEventType,
  classifyExaminationKeyboardEvent,
  createInitialSecurityTrackerState,
  evaluateFullscreenTransition,
  evaluateSustainedBlur,
  evaluateVisibilityHidden,
  ExamSecurityPolicyConfig,
  ExamSecurityTrackerState,
  getActiveFullscreenElement,
  markSecurityEventDispatched,
  requestElementFullscreen,
  shouldSuppressDuplicateEvent,
} from '../utils/examSecurityEngine';
import {
  ParticipantExamEventSeverity,
  ParticipantSecurityEventResponse,
  recordParticipantSecurityEvent,
} from '../services/participantPortalService';
import { ApiClientError } from '../services/apiClient';

export interface ExamSecurityWarningBanner {
  severity: ParticipantExamEventSeverity;
  message: string;
}

export interface UseExamSecurityOptions {
  quizId: string | undefined;
  attemptId: string | null;
  accessToken: string | null;
  examActive: boolean;
  policy: ExamSecurityPolicyConfig;
  initialCounts?: {
    violationCount?: number;
    tabSwitchCount?: number;
    fullscreenExitCount?: number;
    flaggedForReview?: boolean;
  };
  examContainerRef: React.RefObject<HTMLDivElement | null>;
  onAutoSubmittedByPolicy: () => void;
  onAttemptExpiredDuringEvent: () => void;
}

export function useExamSecurity({
  quizId,
  attemptId,
  accessToken,
  examActive,
  policy,
  initialCounts,
  examContainerRef,
  onAutoSubmittedByPolicy,
  onAttemptExpiredDuringEvent,
}: UseExamSecurityOptions) {
  const [tracker, setTracker] = useState<ExamSecurityTrackerState>(() =>
    createInitialSecurityTrackerState(
      policy,
      initialCounts,
      Boolean(getActiveFullscreenElement())
    )
  );
  const [warningBanner, setWarningBanner] = useState<ExamSecurityWarningBanner | null>(null);
  const trackerRef = useRef<ExamSecurityTrackerState>(tracker);
  const blurTimerRef = useRef<number | null>(null);

  useEffect(() => {
    trackerRef.current = tracker;
  }, [tracker]);

  // Synchronize state cleanly when an attempt starts or recovers on refresh
  useEffect(() => {
    const currentlyFullscreen = Boolean(getActiveFullscreenElement());
    const next = createInitialSecurityTrackerState(
      policy,
      initialCounts,
      currentlyFullscreen
    );
    trackerRef.current = next;
    setTracker(next);
    if (!examActive) {
      setWarningBanner(null);
    }
  }, [
    attemptId,
    examActive,
    policy.fullscreenRequired,
    policy.tabSwitchWarningsEnabled,
    policy.maxPermittedViolations,
    policy.violationResponsePolicy,
    initialCounts?.violationCount,
    initialCounts?.tabSwitchCount,
    initialCounts?.fullscreenExitCount,
    initialCounts?.flaggedForReview,
  ]);

  const dispatchSecurityEvent = useCallback(
    async (eventType: ClientExamSecurityEventType, details: string | null) => {
      if (!quizId || !attemptId || !accessToken || !examActive) return;

      try {
        const res: ParticipantSecurityEventResponse = await recordParticipantSecurityEvent(
          quizId,
          attemptId,
          {
            eventType,
            details,
            clientTimestamp: new Date().toISOString(),
          },
          accessToken
        );

        const nextTracker: ExamSecurityTrackerState = {
          ...trackerRef.current,
          violationCount: res.violationCount,
          tabSwitchCount: res.tabSwitchCount,
          fullscreenExitCount: res.fullscreenExitCount,
          flaggedForReview: res.flaggedForReview,
          pausedByPolicy:
            res.thresholdReached && res.violationResponsePolicy === 'PAUSE_ON_THRESHOLD'
              ? true
              : trackerRef.current.pausedByPolicy,
        };
        trackerRef.current = nextTracker;
        setTracker(nextTracker);

        if (res.warningMessage) {
          setWarningBanner({
            severity: res.severity,
            message: res.warningMessage,
          });
        }

        if (res.autoSubmitted || res.attemptStatus !== 'IN_PROGRESS') {
          onAutoSubmittedByPolicy();
        }
      } catch (err) {
        if (err instanceof ApiClientError && err.status === 409) {
          onAttemptExpiredDuringEvent();
        }
      }
    },
    [
      accessToken,
      attemptId,
      examActive,
      onAttemptExpiredDuringEvent,
      onAutoSubmittedByPolicy,
      quizId,
    ]
  );

  const triggerMonitoredEvent = useCallback(
    (eventType: ClientExamSecurityEventType, details: string | null) => {
      if (!examActive) return;
      const nowMs = Date.now();
      if (shouldSuppressDuplicateEvent(trackerRef.current, eventType, nowMs)) {
        return;
      }
      const next = markSecurityEventDispatched(trackerRef.current, eventType, nowMs);
      trackerRef.current = next;
      setTracker(next);
      void dispatchSecurityEvent(eventType, details);
    },
    [dispatchSecurityEvent, examActive]
  );

  const enterFullscreen = useCallback(async (): Promise<boolean> => {
    const target =
      examContainerRef.current ??
      (typeof document !== 'undefined' ? document.documentElement : null);
    const entered = await requestElementFullscreen(target);
    if (entered) {
      const next: ExamSecurityTrackerState = {
        ...trackerRef.current,
        isFullscreen: true,
        fullscreenBlocking: false,
      };
      trackerRef.current = next;
      setTracker(next);
    }
    return entered;
  }, [examContainerRef]);

  const acknowledgePauseAndContinue = useCallback(async () => {
    if (policy.fullscreenRequired && !getActiveFullscreenElement()) {
      const entered = await enterFullscreen();
      if (!entered) {
        return false;
      }
    }
    const next: ExamSecurityTrackerState = {
      ...trackerRef.current,
      pausedByPolicy: false,
    };
    trackerRef.current = next;
    setTracker(next);
    return true;
  }, [enterFullscreen, policy.fullscreenRequired]);

  useEffect(() => {
    if (!examActive) {
      return;
    }

    const handleFullscreenChange = () => {
      const isNowFullscreen = Boolean(getActiveFullscreenElement());
      const { nextState, eventToRecord, details } = evaluateFullscreenTransition(
        trackerRef.current,
        policy,
        isNowFullscreen,
        examActive,
        Date.now()
      );
      trackerRef.current = nextState;
      setTracker(nextState);
      if (eventToRecord) {
        void dispatchSecurityEvent(eventToRecord, details);
      }
    };

    const handleVisibilityChange = () => {
      if (document.visibilityState === 'hidden') {
        if (blurTimerRef.current !== null) {
          window.clearTimeout(blurTimerRef.current);
          blurTimerRef.current = null;
        }
        const { nextState, eventToRecord } = evaluateVisibilityHidden(
          trackerRef.current,
          policy,
          document.visibilityState,
          examActive,
          Date.now()
        );
        trackerRef.current = nextState;
        setTracker(nextState);
        if (eventToRecord) {
          void dispatchSecurityEvent(eventToRecord, 'tab_visibility_hidden');
        }
      } else if (document.visibilityState === 'visible') {
        if (blurTimerRef.current !== null) {
          window.clearTimeout(blurTimerRef.current);
          blurTimerRef.current = null;
        }
      }
    };

    const handleWindowBlur = () => {
      if (!policy.tabSwitchWarningsEnabled) return;
      if (blurTimerRef.current !== null) {
        window.clearTimeout(blurTimerRef.current);
      }
      // Debounce transient focus flickers (e.g. browser prompts) so we only log sustained focus loss
      blurTimerRef.current = window.setTimeout(() => {
        blurTimerRef.current = null;
        const { nextState, eventToRecord } = evaluateSustainedBlur(
          trackerRef.current,
          policy,
          document.visibilityState === 'hidden',
          document.hasFocus(),
          examActive,
          Date.now()
        );
        trackerRef.current = nextState;
        setTracker(nextState);
        if (eventToRecord) {
          void dispatchSecurityEvent(eventToRecord, 'sustained_window_blur');
        }
      }, 850);
    };

    const handleWindowFocus = () => {
      if (blurTimerRef.current !== null) {
        window.clearTimeout(blurTimerRef.current);
        blurTimerRef.current = null;
      }
    };

    const handleCopyOrCut = (event: ClipboardEvent) => {
      event.preventDefault();
      triggerMonitoredEvent('COPY_ATTEMPT', `clipboard_${event.type}`);
    };

    const handlePaste = (event: ClipboardEvent) => {
      event.preventDefault();
      triggerMonitoredEvent('PASTE_ATTEMPT', 'clipboard_paste');
    };

    const handleContextMenu = (event: MouseEvent) => {
      event.preventDefault();
      triggerMonitoredEvent('CONTEXT_MENU_ATTEMPT', 'context_menu_blocked');
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      const result = classifyExaminationKeyboardEvent(event, examActive);
      if (!result.allowDefault && result.detectedEvent) {
        event.preventDefault();
        triggerMonitoredEvent(result.detectedEvent, result.details);
      }
    };

    document.addEventListener('fullscreenchange', handleFullscreenChange);
    document.addEventListener('webkitfullscreenchange', handleFullscreenChange as EventListener);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    window.addEventListener('blur', handleWindowBlur);
    window.addEventListener('focus', handleWindowFocus);
    document.addEventListener('copy', handleCopyOrCut);
    document.addEventListener('cut', handleCopyOrCut);
    document.addEventListener('paste', handlePaste);
    document.addEventListener('contextmenu', handleContextMenu);
    window.addEventListener('keydown', handleKeyDown);

    return () => {
      if (blurTimerRef.current !== null) {
        window.clearTimeout(blurTimerRef.current);
        blurTimerRef.current = null;
      }
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      document.removeEventListener(
        'webkitfullscreenchange',
        handleFullscreenChange as EventListener
      );
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.removeEventListener('blur', handleWindowBlur);
      window.removeEventListener('focus', handleWindowFocus);
      document.removeEventListener('copy', handleCopyOrCut);
      document.removeEventListener('cut', handleCopyOrCut);
      document.removeEventListener('paste', handlePaste);
      document.removeEventListener('contextmenu', handleContextMenu);
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [
    dispatchSecurityEvent,
    examActive,
    policy,
    triggerMonitoredEvent,
  ]);

  return {
    isFullscreen: tracker.isFullscreen,
    fullscreenBlocking: tracker.fullscreenBlocking,
    pausedByPolicy: tracker.pausedByPolicy,
    violationCount: tracker.violationCount,
    tabSwitchCount: tracker.tabSwitchCount,
    fullscreenExitCount: tracker.fullscreenExitCount,
    flaggedForReview: tracker.flaggedForReview,
    warningBanner,
    dismissWarningBanner: () => setWarningBanner(null),
    enterFullscreen,
    acknowledgePauseAndContinue,
  };
}
