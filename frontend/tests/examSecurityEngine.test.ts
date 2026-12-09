import test from 'node:test';
import assert from 'node:assert/strict';
import {
  classifyExaminationKeyboardEvent,
  createInitialSecurityTrackerState,
  evaluateFullscreenTransition,
  evaluateSustainedBlur,
  evaluateVisibilityHidden,
  type ExamSecurityPolicyConfig,
  markSecurityEventDispatched,
  shouldSuppressDuplicateEvent,
} from '../src/utils/examSecurityEngine.ts';

const DEFAULT_POLICY: ExamSecurityPolicyConfig = {
  fullscreenRequired: true,
  tabSwitchWarningsEnabled: true,
  maxPermittedViolations: 5,
  violationResponsePolicy: 'FLAG_FOR_REVIEW',
};

test('fullscreen entry, exit, and return transitions update blocking state and emit accurate events', () => {
  const initial = createInitialSecurityTrackerState(DEFAULT_POLICY, undefined, false);
  assert.equal(initial.fullscreenBlocking, true);

  // Entering fullscreen clears blocking and records FULLSCREEN_REENTER
  const entered = evaluateFullscreenTransition(initial, DEFAULT_POLICY, true, true, 1000);
  assert.equal(entered.nextState.isFullscreen, true);
  assert.equal(entered.nextState.fullscreenBlocking, false);
  assert.equal(entered.eventToRecord, 'FULLSCREEN_REENTER');

  // Exiting fullscreen restores blocking and emits FULLSCREEN_EXIT
  const exited = evaluateFullscreenTransition(entered.nextState, DEFAULT_POLICY, false, true, 5000);
  assert.equal(exited.nextState.isFullscreen, false);
  assert.equal(exited.nextState.fullscreenBlocking, true);
  assert.equal(exited.eventToRecord, 'FULLSCREEN_EXIT');
});

test('visibility changes emit TAB_SWITCH and suppress duplicate WINDOW_BLUR for same incident', () => {
  const initial = createInitialSecurityTrackerState(DEFAULT_POLICY, undefined, true);

  const hidden = evaluateVisibilityHidden(initial, DEFAULT_POLICY, 'hidden', true, 10_000);
  assert.equal(hidden.eventToRecord, 'TAB_SWITCH');

  // Immediate WINDOW_BLUR within blur suppression window must not double-count
  const redundantBlur = evaluateSustainedBlur(
    hidden.nextState,
    DEFAULT_POLICY,
    false,
    false,
    true,
    10_500
  );
  assert.equal(redundantBlur.eventToRecord, null);
});

test('sustained blur emits WINDOW_BLUR when document stayed visible, while transient regain suppresses blur', () => {
  const initial = createInitialSecurityTrackerState(DEFAULT_POLICY, undefined, true);

  // Regained focus -> no blur violation
  const focusRegained = evaluateSustainedBlur(initial, DEFAULT_POLICY, false, true, true, 20_000);
  assert.equal(focusRegained.eventToRecord, null);

  // Focus still lost -> WINDOW_BLUR recorded
  const sustainedBlur = evaluateSustainedBlur(initial, DEFAULT_POLICY, false, false, true, 20_000);
  assert.equal(sustainedBlur.eventToRecord, 'WINDOW_BLUR');
});

test('duplicate identical events within dedupe window are suppressed', () => {
  let state = createInitialSecurityTrackerState(DEFAULT_POLICY, undefined, true);
  state = markSecurityEventDispatched(state, 'COPY_ATTEMPT', 30_000);

  assert.equal(shouldSuppressDuplicateEvent(state, 'COPY_ATTEMPT', 31_500), true);
  assert.equal(shouldSuppressDuplicateEvent(state, 'COPY_ATTEMPT', 32_500), false);
});

test('refresh and active-attempt recovery preserve server counts and enforce fullscreen re-entry', () => {
  const recovered = createInitialSecurityTrackerState(
    {
      ...DEFAULT_POLICY,
      violationResponsePolicy: 'PAUSE_ON_THRESHOLD',
      maxPermittedViolations: 3,
    },
    {
      violationCount: 3,
      tabSwitchCount: 2,
      fullscreenExitCount: 1,
      flaggedForReview: true,
    },
    false
  );

  assert.equal(recovered.violationCount, 3);
  assert.equal(recovered.tabSwitchCount, 2);
  assert.equal(recovered.fullscreenExitCount, 1);
  assert.equal(recovered.flaggedForReview, true);
  assert.equal(recovered.fullscreenBlocking, true);
  assert.equal(recovered.pausedByPolicy, true);
});

test('keyboard classification preserves accessible navigation and number keys while flagging copy/devtools shortcuts', () => {
  for (const allowedKey of ['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Tab', 'Enter', ' ', '1', '2', '3', '4']) {
    const res = classifyExaminationKeyboardEvent({ key: allowedKey }, true);
    assert.equal(res.allowDefault, true, `Expected ${allowedKey} to remain allowed`);
    assert.equal(res.detectedEvent, null);
  }

  const copyRes = classifyExaminationKeyboardEvent({ key: 'c', ctrlKey: true }, true);
  assert.equal(copyRes.allowDefault, false);
  assert.equal(copyRes.detectedEvent, 'COPY_ATTEMPT');

  const pasteRes = classifyExaminationKeyboardEvent({ key: 'v', ctrlKey: true }, true);
  assert.equal(pasteRes.allowDefault, false);
  assert.equal(pasteRes.detectedEvent, 'PASTE_ATTEMPT');

  const devToolsRes = classifyExaminationKeyboardEvent({ key: 'I', ctrlKey: true, shiftKey: true }, true);
  assert.equal(devToolsRes.allowDefault, false);
  assert.equal(devToolsRes.detectedEvent, 'SHORTCUT_ATTEMPT');
});
