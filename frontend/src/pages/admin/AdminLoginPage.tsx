import React, { useEffect, useMemo, useState } from 'react';
import { Link, Location, useLocation, useNavigate } from 'react-router-dom';
import { ArrowLeft, KeyRound, ShieldCheck } from 'lucide-react';
import { AppPageLayout } from '../../components/layout';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppSectionHeader,
} from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { ApiClientError } from '../../services/apiClient';
import { getPasswordUtf8ByteLength } from '../../utils/authValidation';

interface AdminLoginFormState {
  username: string;
  password: string;
}

type AdminLoginFieldErrors = Partial<Record<keyof AdminLoginFormState, string>>;

interface LocationState {
  from?: Location;
}

const BCRYPT_MAX_BYTES = 72;

function resolvePostLoginDestination(state: unknown): string {
  const from = (state as LocationState | null)?.from;
  if (!from || typeof from.pathname !== 'string') {
    return '/admin';
  }
  if (!from.pathname.startsWith('/admin') || from.pathname === '/admin/login') {
    return '/admin';
  }
  return `${from.pathname}${from.search ?? ''}${from.hash ?? ''}`;
}

function validateAdminLoginForm(form: AdminLoginFormState): AdminLoginFieldErrors {
  const errors: AdminLoginFieldErrors = {};

  if (!form.username || form.username.trim().length === 0) {
    errors.username = 'Username is required';
  }

  if (!form.password || form.password.trim().length === 0) {
    errors.password = 'Password is required';
  } else if (getPasswordUtf8ByteLength(form.password) > BCRYPT_MAX_BYTES) {
    errors.password = 'Password must not exceed 72 UTF-8 bytes';
  }

  return errors;
}

export const AdminLoginPage: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const {
    isAuthenticated,
    isLoading: isSessionLoading,
    sessionMessage,
    clearSessionMessage,
    login,
  } = useAdminAuth();

  const [form, setForm] = useState<AdminLoginFormState>({
    username: '',
    password: '',
  });
  const [fieldErrors, setFieldErrors] = useState<AdminLoginFieldErrors>({});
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

  const updateField = (field: keyof AdminLoginFormState, value: string) => {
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

    const validationErrors = validateAdminLoginForm(form);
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
      await login(form.username, form.password);
      navigate(destination, { replace: true });
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.validationErrors) {
          setFieldErrors(err.validationErrors as AdminLoginFieldErrors);
        }
        if (err.status === 429 && err.retryAfterSeconds) {
          setSubmitError(`${err.message} Please retry after ${err.retryAfterSeconds}s.`);
        } else {
          setSubmitError(err.message);
        }
      } else {
        setSubmitError('An unexpected error occurred during admin sign in. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const navItems = [{ label: 'Public Site', to: '/', end: true }];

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
      <div className="portal-stack" style={{ maxWidth: '580px', margin: '0 auto' }}>
        <AppCard
          variant="surface"
          accent="blue"
          padding="lg"
          navyFooter={
            <>
              <span style={{ fontSize: '0.84rem', color: '#cbd5e1' }}>
                Authorized THIRAN 2027 administrators only. Isolated from participant sessions.
              </span>
              <span className="cad-card-footer-kicker">THIRAN 2027 · ADMIN CONSOLE</span>
            </>
          }
        >
          <AppSectionHeader
            eyebrow="ADMINISTRATION ACCESS"
            title="Admin Console Sign In"
            subtitle="Sign in with your administrator username and password to manage competition phases, quizzes, monitoring, and shortlisting."
            headingAs="h1"
          />

          {sessionMessage && !submitError && (
            <div style={{ marginTop: '20px' }}>
              <AppAlert tone="warning" title="Admin Session Notice" onDismiss={clearSessionMessage}>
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
              name="username"
              label="Administrator Username"
              placeholder="simulathon_admin"
              hint="TRIMMED ON SUBMIT"
              autoComplete="username"
              value={form.username}
              onChange={(e) => updateField('username', e.target.value)}
              error={fieldErrors.username}
              required
              disabled={isSubmitting}
            />

            <AppInput
              name="password"
              type="password"
              label="Password"
              placeholder="Enter administrator password"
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
                paddingTop: '6px',
              }}
            >
              <AppBadge tone="neutral">
                <ShieldCheck size={13} />
                <span>ROLE_ADMIN PROTECTED</span>
              </AppBadge>

              <AppButton
                type="submit"
                variant="primary"
                loading={isSubmitting}
                disabled={isSubmitting}
                leftIcon={<KeyRound size={16} />}
              >
                {isSubmitting ? 'Signing In...' : 'Sign In to Console'}
              </AppButton>
            </div>
          </form>
        </AppCard>
      </div>
    </AppPageLayout>
  );
};

export default AdminLoginPage;
