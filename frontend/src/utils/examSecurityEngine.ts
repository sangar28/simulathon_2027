export type ExamViolationPolicy =
  | 'WARN_ONLY'
  | 'FLAG_FOR_REVIEW'
  | 'PAUSE_ON_THRESHOLD'
  | 'AUTO_SUBMIT';

export type ClientExamSecurityEventType =
  | 'TAB_SWITCH'
  | 'WINDOW_BLUR'
  | 'FULLSCREEN_EXIT'
  | 'FULLSCREEN_REENTER'
  | 'COPY_ATTEMPT'
  | 'PASTE_ATTEMPT'
  | 'CONTEXT_MENU_ATTEMPT'
  | 'SHORTCUT_ATTEMPT';

export interface ExamSecurityPolicyConfig {
  fullscreenRequired: boolean;
  tabSwitchWarningsEnabled: boolean;
  maxPermittedViolations: number;
  violationResponsePolicy: ExamViolationPolicy;
}

export interface ExamSecurityTrackerState {
  isFullscreen: boolean;
  fullscreenBlocking: boolean;
  pausedByPolicy: boolean;
  violationCount: number;
  tabSwitchCount: number;
  fullscreenExitCount: number;
  flaggedForReview: boolean;
  lastEventTimestampByType: Partial<Record<ClientExamSecurityEventType, number>>;
  lastTabSwitchAtMs: number | null;
}

export interface KeyDownLike {
  key: string;
  ctrlKey?: boolean;
  metaKey?: boolean;
  altKey?: boolean;
  shiftKey?: boolean;
}

export interface KeyboardEvaluationResult {
  allowDefault: boolean;
  detectedEvent: ClientExamSecurityEventType | null;
  details: string | null;
}

export const DEFAULT_DEDUPE_WINDOW_MS = 2000;
export const DEFAULT_BLUR_SUPPRESSION_MS = 1200;

export function createInitialSecurityTrackerState(
  policy: ExamSecurityPolicyConfig,
  initialCounts?: {
    violationCount?: number;
    tabSwitchCount?: number;
    fullscreenExitCount?: number;
    flaggedForReview?: boolean;
  },
  isCurrentlyFullscreen = false
): ExamSecurityTrackerState {
  const violationCount = initialCounts?.violationCount ?? 0;
  const thresholdReached =
    policy.maxPermittedViolations > 0 && violationCount >= policy.maxPermittedViolations;

  return {
    isFullscreen: isCurrentlyFullscreen,
    fullscreenBlocking: policy.fullscreenRequired && !isCurrentlyFullscreen,
    pausedByPolicy:
      policy.violationResponsePolicy === 'PAUSE_ON_THRESHOLD' &&
      thresholdReached &&
      !isCurrentlyFullscreen,
    violationCount,
    tabSwitchCount: initialCounts?.tabSwitchCount ?? 0,
    fullscreenExitCount: initialCounts?.fullscreenExitCount ?? 0,
    flaggedForReview: Boolean(initialCounts?.flaggedForReview),
    lastEventTimestampByType: {},
    lastTabSwitchAtMs: null,
  };
}

export function shouldSuppressDuplicateEvent(
  state: ExamSecurityTrackerState,
  eventType: ClientExamSecurityEventType,
  nowMs: number,
  dedupeWindowMs = DEFAULT_DEDUPE_WINDOW_MS
): boolean {
  const lastAt = state.lastEventTimestampByType[eventType];
  if (lastAt !== undefined && nowMs - lastAt < dedupeWindowMs) {
    return true;
  }
  if (
    eventType === 'WINDOW_BLUR' &&
    state.lastTabSwitchAtMs !== null &&
    nowMs - state.lastTabSwitchAtMs < DEFAULT_BLUR_SUPPRESSION_MS
  ) {
    return true;
  }
  return false;
}

export function markSecurityEventDispatched(
  state: ExamSecurityTrackerState,
  eventType: ClientExamSecurityEventType,
  nowMs: number
): ExamSecurityTrackerState {
  return {
    ...state,
    lastEventTimestampByType: {
      ...state.lastEventTimestampByType,
      [eventType]: nowMs,
    },
    lastTabSwitchAtMs: eventType === 'TAB_SWITCH' ? nowMs : state.lastTabSwitchAtMs,
  };
}

export function evaluateFullscreenTransition(
  state: ExamSecurityTrackerState,
  policy: ExamSecurityPolicyConfig,
  isFullscreenNow: boolean,
  attemptInProgress: boolean,
  nowMs: number
): {
  nextState: ExamSecurityTrackerState;
  eventToRecord: ClientExamSecurityEventType | null;
  details: string | null;
} {
  const wasFullscreen = state.isFullscreen;
  if (wasFullscreen === isFullscreenNow) {
    return {
      nextState: {
        ...state,
        fullscreenBlocking: attemptInProgress && policy.fullscreenRequired && !isFullscreenNow,
      },
      eventToRecord: null,
      details: null,
    };
  }

  if (!attemptInProgress) {
    return {
      nextState: {
        ...state,
        isFullscreen: isFullscreenNow,
        fullscreenBlocking: false,
      },
      eventToRecord: null,
      details: null,
    };
  }

  if (wasFullscreen && !isFullscreenNow) {
    const isDuplicate = shouldSuppressDuplicateEvent(state, 'FULLSCREEN_EXIT', nowMs);
    const updatedBase: ExamSecurityTrackerState = {
      ...state,
      isFullscreen: false,
      fullscreenBlocking: policy.fullscreenRequired,
    };
    return {
      nextState: isDuplicate
        ? updatedBase
        : markSecurityEventDispatched(updatedBase, 'FULLSCREEN_EXIT', nowMs),
      eventToRecord: isDuplicate ? null : 'FULLSCREEN_EXIT',
      details: isDuplicate ? null : 'fullscreen_exited',
    };
  }

  // Returned to fullscreen
  const reenteredBase: ExamSecurityTrackerState = {
    ...state,
    isFullscreen: true,
    fullscreenBlocking: false,
  };
  return {
    nextState: markSecurityEventDispatched(reenteredBase, 'FULLSCREEN_REENTER', nowMs),
    eventToRecord: 'FULLSCREEN_REENTER',
    details: 'fullscreen_reentered',
  };
}

export function evaluateVisibilityHidden(
  state: ExamSecurityTrackerState,
  policy: ExamSecurityPolicyConfig,
  visibilityState: 'visible' | 'hidden' | string,
  attemptInProgress: boolean,
  nowMs: number
): {
  nextState: ExamSecurityTrackerState;
  eventToRecord: ClientExamSecurityEventType | null;
} {
  if (!attemptInProgress || !policy.tabSwitchWarningsEnabled || visibilityState !== 'hidden') {
    return { nextState: state, eventToRecord: null };
  }

  if (shouldSuppressDuplicateEvent(state, 'TAB_SWITCH', nowMs)) {
    return { nextState: state, eventToRecord: null };
  }

  return {
    nextState: markSecurityEventDispatched(state, 'TAB_SWITCH', nowMs),
    eventToRecord: 'TAB_SWITCH',
  };
}

export function evaluateSustainedBlur(
  state: ExamSecurityTrackerState,
  policy: ExamSecurityPolicyConfig,
  isDocumentHidden: boolean,
  hasFocusNow: boolean,
  attemptInProgress: boolean,
  nowMs: number
): {
  nextState: ExamSecurityTrackerState;
  eventToRecord: ClientExamSecurityEventType | null;
} {
  if (
    !attemptInProgress ||
    !policy.tabSwitchWarningsEnabled ||
    isDocumentHidden ||
    hasFocusNow
  ) {
    return { nextState: state, eventToRecord: null };
  }

  if (shouldSuppressDuplicateEvent(state, 'WINDOW_BLUR', nowMs)) {
    return { nextState: state, eventToRecord: null };
  }

  return {
    nextState: markSecurityEventDispatched(state, 'WINDOW_BLUR', nowMs),
    eventToRecord: 'WINDOW_BLUR',
  };
}

/**
 * Browser-level keyboard restriction classifier.
 * Preserves normal typing, arrow navigation, Enter/Space/Tab, and digit keys (1-9)
 * while detecting browser clipboard / devtools shortcuts where browser APIs permit.
 */
export function classifyExaminationKeyboardEvent(
  event: KeyDownLike,
  examActive: boolean
): KeyboardEvaluationResult {
  if (!examActive) {
    return { allowDefault: true, detectedEvent: null, details: null };
  }

  const key = event.key ?? '';
  const lowerKey = key.toLowerCase();
  const hasPrimaryMod = Boolean(event.ctrlKey || event.metaKey);

  // Never intercept OS shortcuts or normal unmodified keys / arrow / tab / digit navigation
  if (key === 'F12') {
    return { allowDefault: false, detectedEvent: 'SHORTCUT_ATTEMPT', details: 'devtools_f12' };
  }

  if (hasPrimaryMod && event.shiftKey && ['i', 'j', 'c', 'k'].includes(lowerKey)) {
    return {
      allowDefault: false,
      detectedEvent: 'SHORTCUT_ATTEMPT',
      details: `devtools_shortcut_${lowerKey}`,
    };
  }

  if (hasPrimaryMod && !event.altKey) {
    if (lowerKey === 'c' || lowerKey === 'x') {
      return {
        allowDefault: false,
        detectedEvent: 'COPY_ATTEMPT',
        details: `clipboard_${lowerKey === 'x' ? 'cut' : 'copy'}_shortcut`,
      };
    }
    if (lowerKey === 'v') {
      return {
        allowDefault: false,
        detectedEvent: 'PASTE_ATTEMPT',
        details: 'clipboard_paste_shortcut',
      };
    }
    if (['a', 'u', 's', 'p'].includes(lowerKey)) {
      return {
        allowDefault: false,
        detectedEvent: 'SHORTCUT_ATTEMPT',
        details: `browser_shortcut_${lowerKey}`,
      };
    }
  }

  return { allowDefault: true, detectedEvent: null, details: null };
}

export async function requestElementFullscreen(element: HTMLElement | null): Promise<boolean> {
  if (!element || typeof document === 'undefined') {
    return false;
  }

  const anyEl = element as HTMLElement & {
    webkitRequestFullscreen?: () => Promise<void> | void;
    msRequestFullscreen?: () => Promise<void> | void;
  };

  try {
    if (typeof element.requestFullscreen === 'function') {
      await element.requestFullscreen();
      return Boolean(getActiveFullscreenElement());
    }
    if (typeof anyEl.webkitRequestFullscreen === 'function') {
      await anyEl.webkitRequestFullscreen();
      return Boolean(getActiveFullscreenElement());
    }
    if (typeof anyEl.msRequestFullscreen === 'function') {
      await anyEl.msRequestFullscreen();
      return Boolean(getActiveFullscreenElement());
    }
  } catch {
    return false;
  }
  return false;
}

export function getActiveFullscreenElement(): Element | null {
  if (typeof document === 'undefined') {
    return null;
  }
  const anyDoc = document as Document & {
    webkitFullscreenElement?: Element | null;
    msFullscreenElement?: Element | null;
  };
  return (
    document.fullscreenElement ??
    anyDoc.webkitFullscreenElement ??
    anyDoc.msFullscreenElement ??
    null
  );
}
