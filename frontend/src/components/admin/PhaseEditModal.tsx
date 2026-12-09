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
import { upsertAdminPhase } from '../../services/adminPhaseService';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminPhaseUpsertRequest,
  CompetitionPhase,
  PhaseStatus,
} from '../../types/admin';
import {
  fromDateTimeLocalValue,
  isValidIanaTimezone,
  toDateTimeLocalValue,
  toTimeInputValue,
} from '../../utils/adminDateTime';

export interface PhaseEditModalProps {
  open: boolean;
  phase: CompetitionPhase | null;
  onClose: () => void;
  onSaved: (updated: CompetitionPhase) => void;
}

interface PhaseFormState {
  title: string;
  status: PhaseStatus;
  enabled: boolean;
  timezone: string;
  description: string;
  instructions: string;
  startAt: string;
  endAt: string;
  problemStatementTitle: string;
  problemStatementContent: string;
  problemStatementPublishedAt: string;
  submissionOpenAt: string;
  submissionDeadlineAt: string;
  eventDate: string;
  reportingTime: string;
  eventStartTime: string;
  eventEndTime: string;
  venue: string;
}

type PhaseFormErrors = Partial<Record<keyof PhaseFormState, string>>;

const PHASE_STATUS_OPTIONS: Array<{ value: PhaseStatus; label: string }> = [
  { value: 'DRAFT', label: 'DRAFT — Not visible to participants' },
  { value: 'SCHEDULED', label: 'SCHEDULED — Upcoming competition window' },
  { value: 'OPEN', label: 'OPEN — Active competition phase' },
  { value: 'CLOSED', label: 'CLOSED — Phase concluded' },
];

function createInitialFormState(phase: CompetitionPhase | null): PhaseFormState {
  return {
    title: phase?.title ?? '',
    status: phase?.status ?? 'DRAFT',
    enabled: phase?.enabled ?? true,
    timezone: phase?.timezone ?? 'Asia/Kolkata',
    description: phase?.description ?? '',
    instructions: phase?.instructions ?? '',
    startAt: toDateTimeLocalValue(phase?.startAt),
    endAt: toDateTimeLocalValue(phase?.endAt),
    problemStatementTitle: phase?.problemStatementTitle ?? '',
    problemStatementContent: phase?.problemStatementContent ?? '',
    problemStatementPublishedAt: toDateTimeLocalValue(phase?.problemStatementPublishedAt),
    submissionOpenAt: toDateTimeLocalValue(phase?.submissionOpenAt),
    submissionDeadlineAt: toDateTimeLocalValue(phase?.submissionDeadlineAt),
    eventDate: phase?.eventDate ?? '',
    reportingTime: toTimeInputValue(phase?.reportingTime),
    eventStartTime: toTimeInputValue(phase?.eventStartTime),
    eventEndTime: toTimeInputValue(phase?.eventEndTime),
    venue: phase?.venue ?? '',
  };
}

function optionalTrimmedString(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function validatePhaseForm(form: PhaseFormState): PhaseFormErrors {
  const errors: PhaseFormErrors = {};

  const trimmedTitle = form.title.trim();
  if (!trimmedTitle) {
    errors.title = 'Phase title is required.';
  } else if (trimmedTitle.length > 150) {
    errors.title = 'Phase title must not exceed 150 characters.';
  }

  if (!form.status) {
    errors.status = 'Phase status is required.';
  }

  const trimmedTimezone = form.timezone.trim();
  if (!trimmedTimezone) {
    errors.timezone = 'Timezone is required (for example Asia/Kolkata).';
  } else if (trimmedTimezone.length > 64) {
    errors.timezone = 'Timezone must not exceed 64 characters.';
  } else if (!isValidIanaTimezone(trimmedTimezone)) {
    errors.timezone = 'Enter a valid IANA timezone identifier (e.g. Asia/Kolkata, UTC).';
  }

  const startIso = fromDateTimeLocalValue(form.startAt);
  const endIso = fromDateTimeLocalValue(form.endAt);
  if (form.startAt.trim() && !startIso) {
    errors.startAt = 'Invalid start date/time.';
  }
  if (form.endAt.trim() && !endIso) {
    errors.endAt = 'Invalid end date/time.';
  }
  if (startIso && endIso && new Date(endIso).getTime() <= new Date(startIso).getTime()) {
    errors.endAt = 'Phase end time must be strictly after start time.';
  }

  if (form.problemStatementTitle.trim().length > 200) {
    errors.problemStatementTitle = 'Problem statement title must not exceed 200 characters.';
  }

  const subOpenIso = fromDateTimeLocalValue(form.submissionOpenAt);
  const subDeadlineIso = fromDateTimeLocalValue(form.submissionDeadlineAt);
  if (form.submissionOpenAt.trim() && !subOpenIso) {
    errors.submissionOpenAt = 'Invalid submission opening date/time.';
  }
  if (form.submissionDeadlineAt.trim() && !subDeadlineIso) {
    errors.submissionDeadlineAt = 'Invalid submission deadline date/time.';
  }
  if (
    subOpenIso &&
    subDeadlineIso &&
    new Date(subDeadlineIso).getTime() <= new Date(subOpenIso).getTime()
  ) {
    errors.submissionDeadlineAt = 'Submission deadline must be strictly after submission opening time.';
  }

  if (form.eventStartTime.trim() && form.eventEndTime.trim()) {
    if (form.eventEndTime <= form.eventStartTime) {
      errors.eventEndTime = 'Offline event end time must be strictly after event start time.';
    }
  }

  if (form.venue.trim().length > 255) {
    errors.venue = 'Venue must not exceed 255 characters.';
  }

  return errors;
}

export const PhaseEditModal: React.FC<PhaseEditModalProps> = ({
  open,
  phase,
  onClose,
  onSaved,
}) => {
  const { accessToken } = useAdminAuth();
  const [form, setForm] = useState<PhaseFormState>(() => createInitialFormState(phase));
  const [fieldErrors, setFieldErrors] = useState<PhaseFormErrors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  const descriptionId = useId();
  const instructionsId = useId();
  const problemContentId = useId();

  useEffect(() => {
    if (open) {
      setForm(createInitialFormState(phase));
      setFieldErrors({});
      setSubmitError(null);
      setIsSaving(false);
    }
  }, [open, phase]);

  const updateField = <K extends keyof PhaseFormState>(key: K, value: PhaseFormState[K]) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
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
    if (!phase || isSaving) return;

    if (!accessToken) {
      setSubmitError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    const errors = validatePhaseForm(form);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setSubmitError('Please review the highlighted fields before saving.');
      return;
    }

    const payload: AdminPhaseUpsertRequest = {
      title: form.title.trim(),
      description: optionalTrimmedString(form.description),
      instructions: optionalTrimmedString(form.instructions),
      timezone: form.timezone.trim() || 'Asia/Kolkata',
      startAt: fromDateTimeLocalValue(form.startAt),
      endAt: fromDateTimeLocalValue(form.endAt),
      status: form.status,
      enabled: form.enabled,
      problemStatementTitle: optionalTrimmedString(form.problemStatementTitle),
      problemStatementContent: optionalTrimmedString(form.problemStatementContent),
      problemStatementPublishedAt: fromDateTimeLocalValue(form.problemStatementPublishedAt),
      submissionOpenAt: fromDateTimeLocalValue(form.submissionOpenAt),
      submissionDeadlineAt: fromDateTimeLocalValue(form.submissionDeadlineAt),
      eventDate: optionalTrimmedString(form.eventDate),
      reportingTime: optionalTrimmedString(form.reportingTime),
      eventStartTime: optionalTrimmedString(form.eventStartTime),
      eventEndTime: optionalTrimmedString(form.eventEndTime),
      venue: optionalTrimmedString(form.venue),
    };

    setIsSaving(true);
    setFieldErrors({});
    setSubmitError(null);

    try {
      const updated = await upsertAdminPhase(phase.phaseCode, payload, accessToken);
      onSaved(updated);
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.validationErrors) {
          setFieldErrors(err.validationErrors as PhaseFormErrors);
        }
        setSubmitError(err.message);
      } else {
        setSubmitError('Unable to save phase configuration. Please try again.');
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
      maxWidth={760}
      eyebrow={phase ? `CONFIGURE ${phase.phaseCode}` : 'CONFIGURE PHASE'}
      title={phase ? `Edit ${phase.title}` : 'Edit Competition Phase'}
      footer={
        <>
          <AppButton variant="secondary" onClick={handleClose} disabled={isSaving}>
            Cancel
          </AppButton>
          <AppButton
            type="submit"
            form="admin-phase-edit-form"
            variant="primary"
            loading={isSaving}
            disabled={isSaving || !phase}
            leftIcon={<Save size={15} />}
          >
            {isSaving ? 'Saving Phase...' : 'Save Phase Configuration'}
          </AppButton>
        </>
      }
    >
      <div className="ds-form">
        <AppAlert tone="info" title="Phase Availability vs. Quiz Timer">
          Start and end timestamps below govern the competition round&apos;s availability window.
          Individual participant quiz attempt timers are configured separately in Quiz Management.
        </AppAlert>

        {submitError && (
          <AppAlert
            tone="danger"
            title="Unable to save phase"
            onDismiss={() => setSubmitError(null)}
          >
            {submitError}
          </AppAlert>
        )}

        <form id="admin-phase-edit-form" className="ds-form" onSubmit={handleSubmit} noValidate>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
            {phase && (
              <AppBadge tone="blue" dot>
                {phase.phaseCode}
              </AppBadge>
            )}
            {phase && <AppBadge tone="neutral">ORDER #{phase.displayOrder}</AppBadge>}
          </div>

          <div className="ds-form-grid-2">
            <AppInput
              name="title"
              label="Phase Title"
              placeholder="Round 1 — Preliminary Engineering Olympiad"
              hint="MAX 150 CHARS"
              value={form.title}
              onChange={(e) => updateField('title', e.target.value)}
              error={fieldErrors.title}
              required
              disabled={isSaving}
            />

            <AppSelect
              name="status"
              label="Phase Status"
              options={PHASE_STATUS_OPTIONS}
              value={form.status}
              onChange={(e) => updateField('status', e.target.value as PhaseStatus)}
              error={fieldErrors.status}
              required
              disabled={isSaving}
            />
          </div>

          <div className="ds-form-grid-2">
            <AppInput
              name="timezone"
              label="Display Timezone"
              placeholder="Asia/Kolkata"
              hint="IANA ZONE ID"
              value={form.timezone}
              onChange={(e) => updateField('timezone', e.target.value)}
              error={fieldErrors.timezone}
              required
              disabled={isSaving}
            />

            <label className={`ds-checkbox-card ${isSaving ? 'disabled' : ''}`}>
              <input
                type="checkbox"
                className="ds-checkbox-input"
                checked={form.enabled}
                onChange={(e) => updateField('enabled', e.target.checked)}
                disabled={isSaving}
              />
              <div>
                <div className="ds-field-label">Phase Enabled</div>
                <div style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)', marginTop: '2px' }}>
                  Controls whether this phase is active in the competition lifecycle.
                </div>
              </div>
            </label>
          </div>

          <div className="ds-field">
            <label htmlFor={descriptionId} className="ds-field-label">
              Description
            </label>
            <textarea
              id={descriptionId}
              className="ds-textarea"
              placeholder="Summary of what happens during this competition phase..."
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
              placeholder="Rules and guidance shown to participants for this round..."
              value={form.instructions}
              onChange={(e) => updateField('instructions', e.target.value)}
              disabled={isSaving}
            />
          </div>

          <div className="ds-form-section">
            <div>
              <h3 className="ds-form-section-title">Phase Availability Window</h3>
              <p className="ds-form-section-subtitle">
                Entered in your local browser time and converted to ISO-8601 UTC (`OffsetDateTime`).
              </p>
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="startAt"
                type="datetime-local"
                label="Phase Start Date & Time"
                value={form.startAt}
                onChange={(e) => updateField('startAt', e.target.value)}
                error={fieldErrors.startAt}
                disabled={isSaving}
              />

              <AppInput
                name="endAt"
                type="datetime-local"
                label="Phase End Date & Time"
                value={form.endAt}
                onChange={(e) => updateField('endAt', e.target.value)}
                error={fieldErrors.endAt}
                disabled={isSaving}
              />
            </div>
          </div>

          <div className="ds-form-section">
            <div>
              <h3 className="ds-form-section-title">Problem Statement &amp; Submission Window</h3>
              <p className="ds-form-section-subtitle">
                Optional fields used primarily for design challenge and submission phases (Round 2+).
              </p>
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="problemStatementTitle"
                label="Problem Statement Title"
                placeholder="Design & Simulation Problem Statement"
                hint="MAX 200 CHARS"
                value={form.problemStatementTitle}
                onChange={(e) => updateField('problemStatementTitle', e.target.value)}
                error={fieldErrors.problemStatementTitle}
                disabled={isSaving}
              />

              <AppInput
                name="problemStatementPublishedAt"
                type="datetime-local"
                label="Published Date & Time"
                value={form.problemStatementPublishedAt}
                onChange={(e) => updateField('problemStatementPublishedAt', e.target.value)}
                error={fieldErrors.problemStatementPublishedAt}
                disabled={isSaving}
              />
            </div>

            <div className="ds-field">
              <label htmlFor={problemContentId} className="ds-field-label">
                Problem Statement Content
              </label>
              <textarea
                id={problemContentId}
                className="ds-textarea"
                placeholder="Detailed problem specification or deliverables..."
                value={form.problemStatementContent}
                onChange={(e) => updateField('problemStatementContent', e.target.value)}
                disabled={isSaving}
              />
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="submissionOpenAt"
                type="datetime-local"
                label="Submission Open Date & Time"
                value={form.submissionOpenAt}
                onChange={(e) => updateField('submissionOpenAt', e.target.value)}
                error={fieldErrors.submissionOpenAt}
                disabled={isSaving}
              />

              <AppInput
                name="submissionDeadlineAt"
                type="datetime-local"
                label="Submission Deadline"
                value={form.submissionDeadlineAt}
                onChange={(e) => updateField('submissionDeadlineAt', e.target.value)}
                error={fieldErrors.submissionDeadlineAt}
                disabled={isSaving}
              />
            </div>
          </div>

          <div className="ds-form-section">
            <div>
              <h3 className="ds-form-section-title">Offline Event Details</h3>
              <p className="ds-form-section-subtitle">
                Optional on-campus reporting schedule and venue details (Round 3).
              </p>
            </div>

            <div className="ds-form-grid-2">
              <AppInput
                name="eventDate"
                type="date"
                label="Event Date"
                value={form.eventDate}
                onChange={(e) => updateField('eventDate', e.target.value)}
                error={fieldErrors.eventDate}
                disabled={isSaving}
              />

              <AppInput
                name="venue"
                label="Venue"
                placeholder="SECE Mechanical CAD Lab"
                hint="MAX 255 CHARS"
                value={form.venue}
                onChange={(e) => updateField('venue', e.target.value)}
                error={fieldErrors.venue}
                disabled={isSaving}
              />
            </div>

            <div className="portal-grid-3">
              <AppInput
                name="reportingTime"
                type="time"
                label="Reporting Time"
                value={form.reportingTime}
                onChange={(e) => updateField('reportingTime', e.target.value)}
                error={fieldErrors.reportingTime}
                disabled={isSaving}
              />

              <AppInput
                name="eventStartTime"
                type="time"
                label="Event Start Time"
                value={form.eventStartTime}
                onChange={(e) => updateField('eventStartTime', e.target.value)}
                error={fieldErrors.eventStartTime}
                disabled={isSaving}
              />

              <AppInput
                name="eventEndTime"
                type="time"
                label="Event End Time"
                value={form.eventEndTime}
                onChange={(e) => updateField('eventEndTime', e.target.value)}
                error={fieldErrors.eventEndTime}
                disabled={isSaving}
              />
            </div>
          </div>
        </form>
      </div>
    </AppModal>
  );
};

export default PhaseEditModal;
