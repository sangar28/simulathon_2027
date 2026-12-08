import React, { useEffect, useMemo, useState } from 'react';
import { Link, Location, useLocation, useNavigate } from 'react-router-dom';
import { ArrowLeft, ArrowRight, KeyRound, ShieldCheck } from 'lucide-react';
import { AppPageLayout } from '../../components/layout';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppSectionHeader,
} from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { ApiClientError } from '../../services/apiClient';
import {
  getPasswordUtf8ByteLength,
  ParticipantLoginFieldErrors,
  ParticipantLoginFormState,
  toParticipantLoginRequest,
  validateParticipantLoginForm,
} from '../../utils/authValidation';

interface LocationState {
  from?: Location;
}

function resolvePostLoginDestination(state: unknown): string {
  const from = (state as LocationState | null)?.from;
  if (!from || typeof from.pathname !== 'string') {
    return '/participant';
  }
  if (!from.pathname.startsWith('/participant')) {
    return '/participant';
  }
  return `${from.pathname}${from.search ?? ''}${from.hash ?? ''}`;
}

export const ParticipantLoginPage: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const { isAuthenticated, isLoading: isSessionLoading, sessionMessage, clearSessionMessage, login } =
    useAuth();

  const [form, setForm] = useState<ParticipantLoginFormState>({
    teamRegistrationId: '',
    email: '',
    password: '',
  });
  const [fieldErrors, setFieldErrors] = useState<ParticipantLoginFieldErrors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const destination = useMemo(
    () => resolvePostLoginDestination(location.state),
    [location.state]
  );

  useEffect(() => {
    if (!isSessionLoading && isAuthenticated) {
      navigate(destination, { replace: true });
    }
  }, [isSessionLoading, isAuthenticated, destination, navigate]);

  const passwordByteCount = useMemo(
    () => getPasswordUtf8ByteLength(form.password),
    [form.password]
  );

  const updateField = (field: keyof ParticipantLoginFormState, value: string) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    setFieldErrors((prev) => {
      if (!prev[field]) return prev;
      const next = { ...prev };
      delete next[field];
      return next;
    });
    if (submitError) setSubmitError(null);
    if (sessionMessage) clearSessionMessage();
  };

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isSubmitting) return;

    const validationErrors = validateParticipantLoginForm(form);
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setSubmitError('Please fix the highlighted fields before signing in.');
      return;
    }

    setIsSubmitting(true);
    setFieldErrors({});
    setSubmitError(null);
    clearSessionMessage();

    try {
      const payload = toParticipantLoginRequest(form);
      await login(payload);
      navigate(destination, { replace: true });
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.validationErrors) {
          setFieldErrors(err.validationErrors as ParticipantLoginFieldErrors);
        }
        if (err.status === 429 && err.retryAfterSeconds) {
          setSubmitError(`${err.message} Please retry after ${err.retryAfterSeconds}s.`);
        } else {
          setSubmitError(err.message);
        }
      } else {
        setSubmitError('An unexpected error occurred during sign in. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const navItems = [
    { label: 'Public Site', to: '/', end: true },
    { label: 'Register', to: '/register', end: true },
    { label: 'Login', to: '/login', end: true },
  ];

  return (
    <AppPageLayout
      navbar={{
        navItems,
        rightSlot: (
          <Link to="/" className="btn-secondary btn-sm ds-focusable">
            <ArrowLeft size={15} />
            <span>Back to Site</span>
          </Link>
        ),
      }}
    >
      <div className="portal-stack" style={{ maxWidth: '640px', margin: '0 auto' }}>
        <AppCard
          variant="surface"
          accent="blue"
          padding="lg"
          navyFooter={
            <>
              <span style={{ fontSize: '0.84rem', color: '#cbd5e1' }}>
                Both Team Leaders and Team Members sign in here using individual credentials.
              </span>
              <span className="cad-card-footer-kicker">THIRAN 2027 · PARTICIPANT PORTAL</span>
            </>
          }
        >
          <AppSectionHeader
            eyebrow="PARTICIPANT ACCESS"
            title="Participant Login"
            subtitle="Sign in with your Team Registration ID, registered participant email, and individual password."
            headingAs="h1"
            actions={
              <AppBadge tone="blue" dot>
                LEADER &amp; MEMBER LOGIN
              </AppBadge>
            }
          />

          {sessionMessage && !submitError && (
            <div style={{ marginTop: '20px' }}>
              <AppAlert tone="warning" title="Session Notice" onDismiss={clearSessionMessage}>
                {sessionMessage}
              </AppAlert>
            </div>
          )}

          {submitError && (
            <div style={{ marginTop: '20px' }}>
              <AppAlert
                tone="danger"
                title="Sign in unsuccessful"
                onDismiss={() => setSubmitError(null)}
              >
                {submitError}
              </AppAlert>
            </div>
          )}

          <form className="ds-form" style={{ marginTop: '24px' }} onSubmit={handleSubmit} noValidate>
            <AppInput
              name="teamRegistrationId"
              label="Team Registration ID"
              placeholder="TH27-SIM-0001"
              hint="TRIMMED & UPPERCASED"
              autoComplete="organization"
              value={form.teamRegistrationId}
              onChange={(e) => updateField('teamRegistrationId', e.target.value)}
              error={fieldErrors.teamRegistrationId}
              required
              disabled={isSubmitting}
            />

            <AppInput
              name="email"
              type="email"
              label="Participant Email"
              placeholder="aarav@psgtech.ac.in"
              hint="LOWERCASED ON SUBMIT"
              autoComplete="email"
              value={form.email}
              onChange={(e) => updateField('email', e.target.value)}
              error={fieldErrors.email}
              required
              disabled={isSubmitting}
            />

            <AppInput
              name="password"
              type="password"
              label="Password"
              placeholder="Enter your participant password"
              hint={`${passwordByteCount} / 72 UTF-8 BYTES`}
              autoComplete="current-password"
              allowPasswordToggle
              value={form.password}
              onChange={(e) => updateField('password', e.target.value)}
              error={fieldErrors.password}
              required
              disabled={isSubmitting}
            />

            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '12px',
                flexWrap: 'wrap',
                paddingTop: '4px',
              }}
            >
              <AppBadge tone="neutral">
                <ShieldCheck size={13} />
                <span>STATELESS JWT SESSION</span>
              </AppBadge>

              <AppButton
                type="submit"
                variant="primary"
                loading={isSubmitting}
                disabled={isSubmitting}
                leftIcon={<KeyRound size={16} />}
              >
                {isSubmitting ? 'Signing In...' : 'Sign In'}
              </AppButton>
            </div>
          </form>

          <div
            style={{
              marginTop: '24px',
              paddingTop: '18px',
              borderTop: '1px solid var(--border-light)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '12px',
              flexWrap: 'wrap',
              fontSize: '0.88rem',
              color: 'var(--ink-secondary)',
            }}
          >
            <span>Haven&apos;t registered your team yet?</span>
            <Link to="/register" className="inline-link ds-focusable">
              <span>Register Team</span>
              <ArrowRight size={15} />
            </Link>
          </div>
        </AppCard>
      </div>
    </AppPageLayout>
  );
};
