import React, { useEffect, useId, useState } from 'react';
import { Save } from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppInput,
  AppModal,
  AppSelect,
} from '../ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { createAdminQuiz, updateAdminQuiz } from '../../services/adminQuizService';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminQuiz,
  AdminQuizCreateRequest,
  AdminQuizUpdateRequest,
  CompetitionPhase,
  ExamViolationPolicy,
  PhaseCode,
  QuizStatus,
} from '../../types/admin';
import { fromDateTimeLocalValue, toDateTimeLocalValue } from '../../utils/adminDateTime';

export interface QuizFormModalProps {
  open: boolean;
  mode: 'create' | 'edit';
  quiz?: AdminQuiz | null;
  phases?: CompetitionPhase[];
  onClose: () => void;
  onSaved: (saved: AdminQuiz, mode: 'create' | 'edit') => void;
}

interface QuizFormState {
  phaseCode: PhaseCode;
  title: string;
  description: string;
  instructions: string;
  status: QuizStatus;
  durationMinutes: string;
  openAt: string;
  closeAt: string;
  totalMarks: string;
  defaultMarksPerQuestion: string;
  qualifyingMark: string;
  negativeMarkingEnabled: boolean;
  defaultNegativeMarks: string;
  maxAttempts: string;
  randomizeQuestions: boolean;
  randomizeOptions: boolean;
  zeroForUnanswered: boolean;
  resultsVisibleImmediately: boolean;
  resultsPublished: boolean;
  fullscreenRequired: boolean;
  tabSwitchWarningsEnabled: boolean;
  maxPermittedViolations: string;
  violationResponsePolicy: ExamViolationPolicy;
}

type QuizFormErrors = Partial<Record<keyof QuizFormState, string>>;

const VIOLATION_POLICY_OPTIONS: Array<{ value: ExamViolationPolicy; label: string }> = [
  { value: 'FLAG_FOR_REVIEW', label: 'FLAG_FOR_REVIEW — Warn and flag attempt for admin review' },
  { value: 'WARN_ONLY', label: 'WARN_ONLY — Display warnings and log audit events only' },
  { value: 'PAUSE_ON_THRESHOLD', label: 'PAUSE_ON_THRESHOLD — Pause & require re-entry on threshold' },
  { value: 'AUTO_SUBMIT', label: 'AUTO_SUBMIT — Auto-submit saved answers on threshold' },
];

const QUIZ_STATUS_OPTIONS: Array<{ value: QuizStatus; label: string }> = [
  { value: 'DRAFT', label: 'DRAFT — Internal configuration' },
  { value: 'SCHEDULED', label: 'SCHEDULED — Upcoming window' },
  { value: 'OPEN', label: 'OPEN — Available in scheduled window' },
  { value: 'CLOSED', label: 'CLOSED — Submissions closed' },
  { value: 'ARCHIVED', label: 'ARCHIVED — Read-only archive' },
];

const DEFAULT_PHASE_OPTIONS: Array<{ value: PhaseCode; label: string }> = [
  { value: 'ROUND_1', label: 'ROUND_1 — Round 1' },
  { value: 'ROUND_2', label: 'ROUND_2 — Round 2' },
  { value: 'ROUND_3', label: 'ROUND_3 — Round 3' },
];

function createInitialFormState(mode: 'create' | 'edit', quiz?: AdminQuiz | null): QuizFormState {
  if (mode === 'edit' && quiz) {
    return {
      phaseCode: quiz.phaseCode,
      title: quiz.title,
      description: quiz.description ?? '',
      instructions: quiz.instructions ?? '',
      status: quiz.status,
      durationMinutes: String(quiz.durationMinutes),
      openAt: toDateTimeLocalValue(quiz.openAt),
      closeAt: toDateTimeLocalValue(quiz.closeAt),
      totalMarks: String(quiz.totalMarks),
      defaultMarksPerQuestion: String(quiz.defaultMarksPerQuestion),
      qualifyingMark: String(quiz.qualifyingMark),
      negativeMarkingEnabled: quiz.negativeMarkingEnabled,
      defaultNegativeMarks: String(quiz.defaultNegativeMarks),
      maxAttempts: String(quiz.maxAttempts),
      randomizeQuestions: quiz.randomizeQuestions,
      randomizeOptions: quiz.randomizeOptions,
      zeroForUnanswered: quiz.zeroForUnanswered,
      resultsVisibleImmediately: quiz.resultsVisibleImmediately,
      resultsPublished: quiz.resultsPublished,
      fullscreenRequired: quiz.fullscreenRequired,
      tabSwitchWarningsEnabled: quiz.tabSwitchWarningsEnabled,
      maxPermittedViolations: String(quiz.maxPermittedViolations),
      violationResponsePolicy: quiz.violationResponsePolicy,
    };
  }

  return {
    phaseCode: 'ROUND_1',
    title: '',
    description: '',
    instructions: '',
    status: 'DRAFT',
    durationMinutes: '30',
    openAt: '',
    closeAt: '',
    totalMarks: '40',
    defaultMarksPerQuestion: '4',
    qualifyingMark: '0',
    negativeMarkingEnabled: false,
    defaultNegativeMarks: '0',
    maxAttempts: '1',
    randomizeQuestions: true,
    randomizeOptions: true,
    zeroForUnanswered: true,
    resultsVisibleImmediately: false,
    resultsPublished: false,
    fullscreenRequired: true,
    tabSwitchWarningsEnabled: true,
    maxPermittedViolations: '5',
    violationResponsePolicy: 'FLAG_FOR_REVIEW',
  };
}

function optionalTrimmed(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function validateQuizForm(
  form: QuizFormState,
  mode: 'create' | 'edit',
  existingQuiz?: AdminQuiz | null
): QuizFormErrors {
  const errors: QuizFormErrors = {};
  const hasAttempts = mode === 'edit' && Boolean(existingQuiz && existingQuiz.attemptCount > 0);

  const title = form.title.trim();
  if (!title) {
    errors.title = 'Quiz title is required.';
  } else if (title.length > 200) {
    errors.title = 'Quiz title must not exceed 200 characters.';
  }

  if (hasAttempts && form.status === 'DRAFT') {
    errors.status = 'Cannot revert quiz to DRAFT status once participant attempts exist.';
  }

  const duration = Number(form.durationMinutes);
  if (!Number.isInteger(duration) || duration < 1 || duration > 600) {
    errors.durationMinutes = 'Duration must be a whole number between 1 and 600 minutes.';
  }

  const openIso = fromDateTimeLocalValue(form.openAt);
  const closeIso = fromDateTimeLocalValue(form.closeAt);
  if (!openIso) {
    errors.openAt = 'Opening date and time is required.';
  }
  if (!closeIso) {
    errors.closeAt = 'Closing date and time is required.';
  }
  if (openIso && closeIso && new Date(closeIso).getTime() <= new Date(openIso).getTime()) {
    errors.closeAt = 'Closing time must be strictly after opening time.';
  }
  if (hasAttempts && existingQuiz && closeIso) {
    if (new Date(closeIso).getTime() < new Date(existingQuiz.closeAt).getTime()) {
      errors.closeAt = 'Cannot shorten quiz closing time once participant attempts exist.';
    }
  }

  const totalMarks = Number(form.totalMarks);
  if (!Number.isFinite(totalMarks) || totalMarks <= 0) {
    errors.totalMarks = 'Total marks must be greater than zero.';
  }

  const defaultMarks = Number(form.defaultMarksPerQuestion);
  if (!Number.isFinite(defaultMarks) || defaultMarks <= 0) {
    errors.defaultMarksPerQuestion = 'Default marks per question must be greater than zero.';
  }

  const qualifyingMark = Number(form.qualifyingMark);
  if (!Number.isFinite(qualifyingMark) || qualifyingMark < 0) {
    errors.qualifyingMark = 'Qualifying mark cannot be negative.';
  } else if (Number.isFinite(totalMarks) && totalMarks > 0 && qualifyingMark > totalMarks) {
    errors.qualifyingMark = 'Qualifying mark cannot exceed total marks.';
  }

  const negativeMarks = Number(form.defaultNegativeMarks);
  if (!Number.isFinite(negativeMarks) || negativeMarks < 0) {
    errors.defaultNegativeMarks = 'Default negative marks cannot be negative.';
  } else if (!form.negativeMarkingEnabled && negativeMarks !== 0) {
    errors.defaultNegativeMarks = 'Default negative marks must be 0 when negative marking is disabled.';
  }

  const maxAttempts = Number(form.maxAttempts);
  if (!Number.isInteger(maxAttempts) || maxAttempts < 1) {
    errors.maxAttempts = 'Maximum attempts must be at least 1.';
  }

  const maxViolations = Number(form.maxPermittedViolations);
  if (!Number.isInteger(maxViolations) || maxViolations < 0 || maxViolations > 100) {
    errors.maxPermittedViolations = 'Maximum permitted violations must be between 0 and 100.';
  }

  return errors;
}

export const QuizFormModal: React.FC<QuizFormModalProps> = ({
  open,
  mode,
  quiz,
  phases,
  onClose,
  onSaved,
}) => {
  const { accessToken } = useAdminAuth();
  const [form, setForm] = useState<QuizFormState>(() => createInitialFormState(mode, quiz));
  const [fieldErrors, setFieldErrors] = useState<QuizFormErrors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  const descriptionId = useId();
  const instructionsId = useId();

  const hasAttempts = mode === 'edit' && Boolean(quiz && quiz.attemptCount > 0);

  useEffect(() => {
    if (open) {
      setForm(createInitialFormState(mode, quiz));
      setFieldErrors({});
      setSubmitError(null);
      setIsSaving(false);
    }
  }, [open, mode, quiz]);

  const phaseOptions =
    phases && phases.length > 0
      ? phases.map((p) => ({ value: p.phaseCode, label: `${p.phaseCode} — ${p.title}` }))
      : DEFAULT_PHASE_OPTIONS;

  const statusOptions = hasAttempts
    ? QUIZ_STATUS_OPTIONS.map((opt) =>
        opt.value === 'DRAFT' ? { ...opt, disabled: true } : opt
      )
    : QUIZ_STATUS_OPTIONS;

  const updateField = <K extends keyof QuizFormState>(key: K, value: QuizFormState[K]) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
    if (submitError) setSubmitError(null);
  };

  const handleNegativeToggle = (checked: boolean) => {
    setForm((prev) => ({
      ...prev,
      negativeMarkingEnabled: checked,
      defaultNegativeMarks: checked ? prev.defaultNegativeMarks : '0',
    }));
    setFieldErrors((prev) => {
      const next = { ...prev };
      delete next.defaultNegativeMarks;
      return next;
    });
    if (submitError) setSubmitError(null);
  };

  const handleClose = () => {
    if (isSaving) return;
    onClose();
  };

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isSaving) return;

    if (!accessToken) {
      setSubmitError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    const errors = validateQuizForm(form, mode, quiz);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setSubmitError('Please fix the highlighted fields before saving.');
      return;
    }

    const openIso = fromDateTimeLocalValue(form.openAt)!;
    const closeIso = fromDateTimeLocalValue(form.closeAt)!;
    const durationMinutes = Number(form.durationMinutes);
    const totalMarks = Number(form.totalMarks);
    const defaultMarksPerQuestion = Number(form.defaultMarksPerQuestion);
    const qualifyingMark = Number(form.qualifyingMark);
    const defaultNegativeMarks = form.negativeMarkingEnabled
      ? Number(form.defaultNegativeMarks)
      : 0;
    const maxAttempts = Number(form.maxAttempts);
    const maxPermittedViolations = Number(form.maxPermittedViolations);

    setIsSaving(true);
    setFieldErrors({});
    setSubmitError(null);

    try {
      let saved: AdminQuiz;
      if (mode === 'create') {
        const selectedPhase = phases?.find((p) => p.phaseCode === form.phaseCode);
        const payload: AdminQuizCreateRequest = {
          phaseId: selectedPhase?.id ?? null,
          phaseCode: form.phaseCode,
          title: form.title.trim(),
          description: optionalTrimmed(form.description),
          instructions: optionalTrimmed(form.instructions),
          status: form.status,
          durationMinutes,
          openAt: openIso,
          closeAt: closeIso,
          totalMarks,
          defaultMarksPerQuestion,
          qualifyingMark,
          negativeMarkingEnabled: form.negativeMarkingEnabled,
          defaultNegativeMarks,
          maxAttempts,
          randomizeQuestions: form.randomizeQuestions,
          randomizeOptions: form.randomizeOptions,
          zeroForUnanswered: form.zeroForUnanswered,
          resultsVisibleImmediately: form.resultsVisibleImmediately,
          fullscreenRequired: form.fullscreenRequired,
          tabSwitchWarningsEnabled: form.tabSwitchWarningsEnabled,
          maxPermittedViolations,
          violationResponsePolicy: form.violationResponsePolicy,
        };
        saved = await createAdminQuiz(payload, accessToken);
      } else {
        if (!quiz) {
          setSubmitError('No quiz selected for editing.');
          setIsSaving(false);
          return;
        }
        const payload: AdminQuizUpdateRequest = {
          title: form.title.trim(),
          description: optionalTrimmed(form.description),
          instructions: optionalTrimmed(form.instructions),
          status: form.status,
          durationMinutes,
          openAt: openIso,
          closeAt: closeIso,
          totalMarks,
          defaultMarksPerQuestion,
          qualifyingMark,
          negativeMarkingEnabled: form.negativeMarkingEnabled,
          defaultNegativeMarks,
          maxAttempts,
          randomizeQuestions: form.randomizeQuestions,
          randomizeOptions: form.randomizeOptions,
          zeroForUnanswered: form.zeroForUnanswered,
          resultsVisibleImmediately: form.resultsVisibleImmediately,
          resultsPublished: form.resultsPublished,
          fullscreenRequired: form.fullscreenRequired,
          tabSwitchWarningsEnabled: form.tabSwitchWarningsEnabled,
          maxPermittedViolations,
          violationResponsePolicy: form.violationResponsePolicy,
        };
        saved = await updateAdminQuiz(quiz.id, payload, accessToken);
      }

      onSaved(saved, mode);
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.validationErrors) {
          setFieldErrors(err.validationErrors as QuizFormErrors);
        }
        setSubmitError(err.message);
      } else {
        setSubmitError('Unable to save quiz configuration. Please try again.');
      }
    } finally {
      setIsSaving(false);
    }
  };

  return (
    <AppModal
      open={open}
      onClose={handleClose}
      closeOnBackdrop={!isSaving}
      maxWidth={800}
      eyebrow={mode === 'create' ? 'NEW QUIZ CONFIGURATION' : 'EDIT QUIZ CONFIGURATION'}
      title={mode === 'create' ? 'Create Quiz' : `Edit ${quiz?.title ?? 'Quiz'}`}
      footer={
        <>
          <AppButton variant="secondary" onClick={handleClose} disabled={isSaving}>
            Cancel
          </AppButton>
          <AppButton
            type="submit"
            form="admin-quiz-form"
            variant="primary"
            loading={isSaving}
            disabled={isSaving}
            leftIcon={<Save size={15} />}
          >
            {isSaving
              ? mode === 'create'
                ? 'Creating Quiz...'
                : 'Saving Changes...'
              : mode === 'create'
                ? 'Create Quiz'
                : 'Save Quiz Changes'}
          </AppButton>
        </>
      }
    >
      <div className="ds-form">
        {hasAttempts && quiz && (
          <AppAlert tone="warning" title="Active Attempts Recorded">
            {quiz.attemptCount} participant attempt(s) already exist. Duration, opening time,
            scoring rules, negative marking, and unanswered policy are locked; closing time cannot be
            shortened and status cannot revert to DRAFT. Updating the qualifying mark recalculates
            team results automatically.
          </AppAlert>
        )}

        {submitError && (
          <AppAlert
            tone="danger"
            title="Unable to save quiz"
            onDismiss={() => setSubmitError(null)}
          >
            {submitError}
          </AppAlert>
        )}

        <form id="admin-quiz-form" className="ds-form" onSubmit={handleSubmit} noValidate>
          <div className="ds-form-grid-2">
            {mode === 'create' ? (
              <AppSelect
                name="phaseCode"
                label="Competition Phase"
                options={phaseOptions}
                value={form.phaseCode}
                onChange={(e) => updateField('phaseCode', e.target.value as PhaseCode)}
                required
                disabled={isSaving}
              />
            ) : (
              <div className="ds-field">
                <span className="ds-field-label">Competition Phase</span>
                <div style={{ paddingTop: '8px' }}>
                  <AppBadge tone="blue" dot>
                    {quiz?.phaseCode} — {quiz?.phaseTitle}
                  </AppBadge>
                </div>
              </div>
            )}

            <AppSelect
              name="status"
              label="Quiz Status"
              options={statusOptions}
              value={form.status}
              onChange={(e) => updateField('status', e.target.value as QuizStatus)}
              error={fieldErrors.status}
              required
              disabled={isSaving}
            />
          </div>

          <AppInput
            name="title"
            label="Quiz Title"
            placeholder="Round 1 — Engineering Olympiad"
            hint="MAX 200 CHARS"
            value={form.title}
            onChange={(e) => updateField('title', e.target.value)}
            error={fieldErrors.title}
            required
            disabled={isSaving}
          />

          <div className="ds-field">
            <label htmlFor={descriptionId} className="ds-field-label">
              Description
            </label>
            <textarea
              id={descriptionId}
              className="ds-textarea"
              placeholder="Overview of topics and structure..."
              value={form.description}
              onChange={(e) => updateField('description', e.target.value)}
              disabled={isSaving}
            />
          </div>

          <div className="ds-field">
            <label htmlFor={instructionsId} className="ds-field-label">
              Participant Instructions
            </label>
            <textarea
              id={instructionsId}
              className="ds-textarea"
              placeholder="Rules, timing policy, and marking scheme shown before starting..."
              value={form.instructions}
              onChange={(e) => updateField('instructions', e.target.value)}
              disabled={isSaving}
            />
          </div>

          <div className="ds-form-section">
            <div>
              <h3 className="ds-form-section-title">Timing &amp; Attempts</h3>
              <p className="ds-form-section-subtitle">
                Attempt deadline is `min(startedAt + durationMinutes, closeAt)`.
              </p>
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="openAt"
                type="datetime-local"
                label="Opening Date & Time"
                value={form.openAt}
                onChange={(e) => updateField('openAt', e.target.value)}
                error={fieldErrors.openAt}
                required
                disabled={isSaving || hasAttempts}
              />

              <AppInput
                name="closeAt"
                type="datetime-local"
                label="Closing Date & Time"
                value={form.closeAt}
                onChange={(e) => updateField('closeAt', e.target.value)}
                error={fieldErrors.closeAt}
                required
                disabled={isSaving}
              />
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="durationMinutes"
                type="number"
                min={1}
                max={600}
                step={1}
                label="Duration (Minutes)"
                hint="1–600 MINS"
                value={form.durationMinutes}
                onChange={(e) => updateField('durationMinutes', e.target.value)}
                error={fieldErrors.durationMinutes}
                required
                disabled={isSaving || hasAttempts}
              />

              <AppInput
                name="maxAttempts"
                type="number"
                min={1}
                step={1}
                label="Maximum Attempts per Participant"
                hint="MIN 1"
                value={form.maxAttempts}
                onChange={(e) => updateField('maxAttempts', e.target.value)}
                error={fieldErrors.maxAttempts}
                required
                disabled={isSaving}
              />
            </div>
          </div>

          <div className="ds-form-section">
            <div>
              <h3 className="ds-form-section-title">Scoring &amp; Negative Marking</h3>
              <p className="ds-form-section-subtitle">
                Qualifying mark changes automatically recalculate team quiz results.
              </p>
            </div>

            <div className="portal-grid-3">
              <AppInput
                name="totalMarks"
                type="number"
                min="0.01"
                step="0.01"
                label="Total Marks"
                value={form.totalMarks}
                onChange={(e) => updateField('totalMarks', e.target.value)}
                error={fieldErrors.totalMarks}
                required
                disabled={isSaving || hasAttempts}
              />

              <AppInput
                name="defaultMarksPerQuestion"
                type="number"
                min="0.01"
                step="0.01"
                label="Default Marks / Question"
                value={form.defaultMarksPerQuestion}
                onChange={(e) => updateField('defaultMarksPerQuestion', e.target.value)}
                error={fieldErrors.defaultMarksPerQuestion}
                required
                disabled={isSaving || hasAttempts}
              />

              <AppInput
                name="qualifyingMark"
                type="number"
                min="0"
                step="0.01"
                label="Qualifying Mark"
                value={form.qualifyingMark}
                onChange={(e) => updateField('qualifyingMark', e.target.value)}
                error={fieldErrors.qualifyingMark}
                required
                disabled={isSaving}
              />
            </div>

            <div className="ds-form-grid-2">
              <label
                className={`ds-checkbox-card ${isSaving || hasAttempts ? 'disabled' : ''}`}
              >
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={form.negativeMarkingEnabled}
                  onChange={(e) => handleNegativeToggle(e.target.checked)}
                  disabled={isSaving || hasAttempts}
                />
                <div>
                  <div className="ds-field-label">Enable Negative Marking</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                    Deducts configured negative marks on incorrect answers.
                  </div>
                </div>
              </label>

              <AppInput
                name="defaultNegativeMarks"
                type="number"
                min="0"
                step="0.01"
                label="Default Negative Marks"
                hint={form.negativeMarkingEnabled ? 'ZERO OR POSITIVE' : 'MUST BE 0 WHEN DISABLED'}
                value={form.defaultNegativeMarks}
                onChange={(e) => updateField('defaultNegativeMarks', e.target.value)}
                error={fieldErrors.defaultNegativeMarks}
                required
                disabled={isSaving || hasAttempts || !form.negativeMarkingEnabled}
              />
            </div>
          </div>

          <div className="ds-form-section">
            <div>
              <h3 className="ds-form-section-title">Delivery &amp; Result Visibility</h3>
            </div>

            <div className="ds-form-grid-2">
              <label className={`ds-checkbox-card ${isSaving ? 'disabled' : ''}`}>
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={form.randomizeQuestions}
                  onChange={(e) => updateField('randomizeQuestions', e.target.checked)}
                  disabled={isSaving}
                />
                <div>
                  <div className="ds-field-label">Randomize Question Order</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                    Persisted per participant attempt.
                  </div>
                </div>
              </label>

              <label className={`ds-checkbox-card ${isSaving ? 'disabled' : ''}`}>
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={form.randomizeOptions}
                  onChange={(e) => updateField('randomizeOptions', e.target.checked)}
                  disabled={isSaving}
                />
                <div>
                  <div className="ds-field-label">Randomize Option Order</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                    Shuffles A–D options per question in each attempt.
                  </div>
                </div>
              </label>

              <label
                className={`ds-checkbox-card ${isSaving || hasAttempts ? 'disabled' : ''}`}
              >
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={form.zeroForUnanswered}
                  onChange={(e) => updateField('zeroForUnanswered', e.target.checked)}
                  disabled={isSaving || hasAttempts}
                />
                <div>
                  <div className="ds-field-label">Zero for Unanswered Questions</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                    Do not apply negative marking to skipped questions.
                  </div>
                </div>
              </label>

              <label className={`ds-checkbox-card ${isSaving ? 'disabled' : ''}`}>
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={form.resultsVisibleImmediately}
                  onChange={(e) => updateField('resultsVisibleImmediately', e.target.checked)}
                  disabled={isSaving}
                />
                <div>
                  <div className="ds-field-label">Results Visible Immediately</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                    Show score summary directly after submission.
                  </div>
                </div>
              </label>

              {mode === 'edit' && (
                <label className={`ds-checkbox-card ${isSaving ? 'disabled' : ''}`}>
                  <input
                    type="checkbox"
                    className="ds-checkbox-input"
                    checked={form.resultsPublished}
                    onChange={(e) => updateField('resultsPublished', e.target.checked)}
                    disabled={isSaving}
                  />
                  <div>
                    <div className="ds-field-label">Results Published</div>
                    <div
                      style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}
                    >
                      Manually publish completed results to participants.
                    </div>
                  </div>
                </label>
              )}
            </div>
          </div>

          <div className="ds-form-section">
            <div>
              <h3 className="ds-form-section-title">Examination Security Policy</h3>
              <p className="ds-form-section-subtitle">
                Configure browser-level fullscreen requirements, focus warnings, and threshold actions.
              </p>
            </div>

            <div className="ds-form-grid-2">
              <label className={`ds-checkbox-card ${isSaving ? 'disabled' : ''}`}>
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={form.fullscreenRequired}
                  onChange={(e) => updateField('fullscreenRequired', e.target.checked)}
                  disabled={isSaving}
                />
                <div>
                  <div className="ds-field-label">Fullscreen Required</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                    Require entering fullscreen before questions appear and warn on exit.
                  </div>
                </div>
              </label>

              <label className={`ds-checkbox-card ${isSaving ? 'disabled' : ''}`}>
                <input
                  type="checkbox"
                  className="ds-checkbox-input"
                  checked={form.tabSwitchWarningsEnabled}
                  onChange={(e) => updateField('tabSwitchWarningsEnabled', e.target.checked)}
                  disabled={isSaving}
                />
                <div>
                  <div className="ds-field-label">Tab-Switch &amp; Focus Warnings</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                    Record visibility changes and sustained focus loss during active attempts.
                  </div>
                </div>
              </label>
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="maxPermittedViolations"
                type="number"
                min="0"
                max="100"
                label="Maximum Permitted Violations"
                hint="0 = UNLIMITED ADVISORY LOGGING"
                value={form.maxPermittedViolations}
                onChange={(e) => updateField('maxPermittedViolations', e.target.value)}
                error={fieldErrors.maxPermittedViolations}
                required
                disabled={isSaving}
              />

              <AppSelect
                name="violationResponsePolicy"
                label="Violation Response Policy"
                options={VIOLATION_POLICY_OPTIONS}
                value={form.violationResponsePolicy}
                onChange={(e) =>
                  updateField('violationResponsePolicy', e.target.value as ExamViolationPolicy)
                }
                disabled={isSaving}
              />
            </div>
          </div>
        </form>
      </div>
    </AppModal>
  );
};

export default QuizFormModal;
