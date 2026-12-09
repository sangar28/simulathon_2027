import React, { useCallback, useEffect, useState } from 'react';
import { RefreshCw, ShieldCheck, UserCheck, UserPlus, UserX } from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppModal,
  AppSectionHeader,
} from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import {
  createAdminAccount,
  listAdminAccounts,
  updateAdminAccountStatus,
} from '../../services/adminManagementService';
import { ApiClientError } from '../../services/apiClient';
import type { AdminAccount } from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';
import { getPasswordUtf8ByteLength } from '../../utils/authValidation';

interface CreateAdminFormState {
  username: string;
  password: string;
  confirmPassword: string;
}

type CreateAdminFieldErrors = Partial<Record<keyof CreateAdminFormState, string>>;

const BCRYPT_MAX_BYTES = 72;

function validateCreateAdminForm(form: CreateAdminFormState): CreateAdminFieldErrors {
  const errors: CreateAdminFieldErrors = {};

  const username = form.username.trim();
  if (!username) {
    errors.username = 'Username is required.';
  } else if (username.length < 3 || username.length > 100) {
    errors.username = 'Username must be between 3 and 100 characters.';
  } else if (/\s/.test(username)) {
    errors.username = 'Username must not contain spaces.';
  }

  if (!form.password || form.password.trim().length === 0) {
    errors.password = 'Password is required.';
  } else if (form.password.length < 8 || form.password.length > 72) {
    errors.password = 'Password must be between 8 and 72 characters.';
  } else if (getPasswordUtf8ByteLength(form.password) > BCRYPT_MAX_BYTES) {
    errors.password = 'Password must not exceed 72 UTF-8 bytes.';
  }

  if (!form.confirmPassword) {
    errors.confirmPassword = 'Please confirm the password.';
  } else if (form.confirmPassword !== form.password) {
    errors.confirmPassword = 'Passwords do not match.';
  }

  return errors;
}

export const AdminAccountsPage: React.FC = () => {
  const { accessToken, profile } = useAdminAuth();

  const [accounts, setAccounts] = useState<AdminAccount[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const [createOpen, setCreateOpen] = useState<boolean>(false);
  const [createForm, setCreateForm] = useState<CreateAdminFormState>({
    username: '',
    password: '',
    confirmPassword: '',
  });
  const [createFieldErrors, setCreateFieldErrors] = useState<CreateAdminFieldErrors>({});
  const [createError, setCreateError] = useState<string | null>(null);
  const [isCreating, setIsCreating] = useState<boolean>(false);

  const [statusTarget, setStatusTarget] = useState<AdminAccount | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [isUpdatingStatus, setIsUpdatingStatus] = useState<boolean>(false);

  const loadAccounts = useCallback(
    async (options: { backgroundRefresh?: boolean; signal?: AbortSignal } = {}) => {
      if (!accessToken) {
        setIsLoading(false);
        setIsRefreshing(false);
        return;
      }

      if (options.backgroundRefresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setLoadError(null);

      try {
        const result = await listAdminAccounts(accessToken, options.signal);
        setAccounts(result);
      } catch (err) {
        if (options.signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        setLoadError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to load administrator accounts right now.'
        );
      } finally {
        if (!options.signal?.aborted) {
          setIsLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [accessToken]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadAccounts({ signal: controller.signal });
    return () => controller.abort();
  }, [loadAccounts]);

  const openCreateModal = () => {
    setSuccessMessage(null);
    setCreateForm({ username: '', password: '', confirmPassword: '' });
    setCreateFieldErrors({});
    setCreateError(null);
    setCreateOpen(true);
  };

  const updateCreateField = <K extends keyof CreateAdminFormState>(key: K, value: string) => {
    setCreateForm((prev) => ({ ...prev, [key]: value }));
    setCreateFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
    if (createError) setCreateError(null);
  };

  const handleCreateSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isCreating) return;
    if (!accessToken) {
      setCreateError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    const errors = validateCreateAdminForm(createForm);
    if (Object.keys(errors).length > 0) {
      setCreateFieldErrors(errors);
      setCreateError('Please fix the highlighted fields before creating the admin account.');
      return;
    }

    setIsCreating(true);
    setCreateFieldErrors({});
    setCreateError(null);

    try {
      const created = await createAdminAccount(
        {
          username: createForm.username.trim(),
          password: createForm.password,
        },
        accessToken
      );
      setCreateOpen(false);
      setCreateForm({ username: '', password: '', confirmPassword: '' });
      setSuccessMessage(`Created regular ADMIN account "${created.username}".`);
      await loadAccounts({ backgroundRefresh: true });
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.validationErrors) {
          setCreateFieldErrors(err.validationErrors as CreateAdminFieldErrors);
        }
        setCreateError(err.message);
      } else {
        setCreateError('Unable to create administrator account. Please try again.');
      }
    } finally {
      setIsCreating(false);
    }
  };

  const handleConfirmStatusChange = async () => {
    if (!statusTarget || isUpdatingStatus) return;
    if (!accessToken) {
      setStatusError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    const targetActive = !statusTarget.active;
    setIsUpdatingStatus(true);
    setStatusError(null);

    try {
      const updated = await updateAdminAccountStatus(statusTarget.id, targetActive, accessToken);
      setStatusTarget(null);
      setSuccessMessage(
        `Administrator "${updated.username}" is now ${updated.active ? 'active' : 'disabled'}.`
      );
      await loadAccounts({ backgroundRefresh: true });
    } catch (err) {
      setStatusError(
        err instanceof ApiClientError
          ? err.message
          : 'Unable to update administrator account status.'
      );
    } finally {
      setIsUpdatingStatus(false);
    }
  };

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="SUPER ADMIN CONTROLS"
          title="Admin Account Management"
          subtitle="Provision regular ADMIN accounts and manage account activation states. Only SUPER_ADMIN users can access this module."
          headingAs="h2"
          actions={
            <div className="admin-action-row">
              <AppButton
                variant="secondary"
                size="sm"
                loading={isRefreshing}
                disabled={isLoading || isRefreshing}
                leftIcon={<RefreshCw size={14} />}
                onClick={() => void loadAccounts({ backgroundRefresh: true })}
              >
                {isRefreshing ? 'Refreshing...' : 'Refresh'}
              </AppButton>
              <AppButton
                variant="primary"
                size="sm"
                leftIcon={<UserPlus size={15} />}
                onClick={openCreateModal}
              >
                Create Admin
              </AppButton>
            </div>
          }
        />

        {successMessage && (
          <div style={{ marginTop: '20px' }}>
            <AppAlert
              tone="success"
              title="Admin Account Updated"
              onDismiss={() => setSuccessMessage(null)}
            >
              {successMessage}
            </AppAlert>
          </div>
        )}

        {loadError && (
          <div style={{ marginTop: '20px' }}>
            <AppAlert tone="danger" title="Failed to load administrators">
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
                <AppButton variant="secondary" size="sm" onClick={() => void loadAccounts()}>
                  Retry
                </AppButton>
              </div>
            </AppAlert>
          </div>
        )}
      </AppCard>

      {isLoading && (
        <AppCard variant="surface" accent="blue" padding="lg">
          <div
            role="status"
            aria-live="polite"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '10px',
              color: 'var(--ink-secondary)',
              fontSize: '0.92rem',
            }}
          >
            <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
            <span>Loading administrator accounts...</span>
          </div>
        </AppCard>
      )}

      {!isLoading && !loadError && accounts.length === 0 && (
        <AppCard variant="surface" accent="amber" padding="lg">
          <div className="admin-empty-state" role="status">
            <div className="admin-empty-icon" aria-hidden="true">
              <ShieldCheck size={20} />
            </div>
            <h3 className="admin-empty-title">No administrator accounts found</h3>
            <p className="admin-empty-copy">
              No administrator records were returned. Refresh or create a regular admin account.
            </p>
          </div>
        </AppCard>
      )}

      {!isLoading && accounts.length > 0 && (
        <AppCard
          variant="surface"
          accent="blue"
          padding="md"
          header={
            <AppSectionHeader
              eyebrow="DIRECTORY"
              title={`Administrator Accounts (${accounts.length})`}
              subtitle="SUPER_ADMIN accounts are protected against accidental self-disabling and deletion of the final active Super Admin."
              headingAs="h3"
            />
          }
        >
          <div className="ds-table-wrap">
            <table className="ds-table">
              <thead>
                <tr>
                  <th>Username</th>
                  <th>Role</th>
                  <th>Status</th>
                  <th>Created</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {accounts.map((account) => {
                  const isSelf = profile?.id === account.id;
                  const isSuper = account.role === 'SUPER_ADMIN';

                  return (
                    <tr key={account.id}>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                          <span className="mono" style={{ fontWeight: 600 }}>
                            {account.username}
                          </span>
                          {isSelf && <AppBadge tone="neutral">YOU</AppBadge>}
                        </div>
                      </td>
                      <td>
                        <AppBadge tone={isSuper ? 'gold' : 'blue'} dot>
                          {account.role}
                        </AppBadge>
                      </td>
                      <td>
                        <AppBadge tone={account.active ? 'success' : 'danger'}>
                          {account.active ? 'ACTIVE' : 'DISABLED'}
                        </AppBadge>
                      </td>
                      <td className="mono">{formatDateTimeDisplay(account.createdAt)}</td>
                      <td>
                        {isSelf ? (
                          <AppBadge tone="neutral">CURRENT ACCOUNT</AppBadge>
                        ) : isSuper ? (
                          <AppBadge tone="gold">PROTECTED</AppBadge>
                        ) : (
                          <AppButton
                            variant={account.active ? 'danger' : 'secondary'}
                            size="sm"
                            leftIcon={
                              account.active ? <UserX size={14} /> : <UserCheck size={14} />
                            }
                            onClick={() => {
                              setSuccessMessage(null);
                              setStatusError(null);
                              setStatusTarget(account);
                            }}
                          >
                            {account.active ? 'Disable' : 'Enable'}
                          </AppButton>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </AppCard>
      )}

      {/* Create Regular Admin Modal */}
      <AppModal
        open={createOpen}
        onClose={() => {
          if (!isCreating) {
            setCreateOpen(false);
            setCreateError(null);
          }
        }}
        closeOnBackdrop={!isCreating}
        maxWidth={540}
        eyebrow="PROVISION ADMIN"
        title="Create Regular Admin Account"
        footer={
          <>
            <AppButton
              variant="secondary"
              disabled={isCreating}
              onClick={() => setCreateOpen(false)}
            >
              Cancel
            </AppButton>
            <AppButton
              type="submit"
              form="create-admin-form"
              variant="primary"
              loading={isCreating}
              disabled={isCreating}
              leftIcon={<UserPlus size={15} />}
            >
              {isCreating ? 'Creating Admin...' : 'Create Admin'}
            </AppButton>
          </>
        }
      >
        <div className="ds-form">
          <AppAlert tone="info" title="Standard ADMIN Role">
            Accounts created here receive the regular <strong>ADMIN</strong> role (phases, quizzes,
            monitoring, shortlisting) and cannot access Admin Account Management.
          </AppAlert>

          {createError && (
            <AppAlert
              tone="danger"
              title="Unable to create admin"
              onDismiss={() => setCreateError(null)}
            >
              {createError}
            </AppAlert>
          )}

          <form id="create-admin-form" className="ds-form" onSubmit={handleCreateSubmit} noValidate>
            <AppInput
              name="username"
              label="Username"
              placeholder="event_coordinator"
              hint="3–100 CHARS · NO SPACES"
              autoComplete="off"
              value={createForm.username}
              onChange={(e) => updateCreateField('username', e.target.value)}
              error={createFieldErrors.username}
              required
              disabled={isCreating}
            />

            <AppInput
              name="password"
              type="password"
              label="Password"
              placeholder="Minimum 8 characters"
              hint="8–72 CHARACTERS"
              autoComplete="new-password"
              allowPasswordToggle
              value={createForm.password}
              onChange={(e) => updateCreateField('password', e.target.value)}
              error={createFieldErrors.password}
              required
              disabled={isCreating}
            />

            <AppInput
              name="confirmPassword"
              type="password"
              label="Confirm Password"
              placeholder="Re-enter password"
              autoComplete="new-password"
              allowPasswordToggle
              value={createForm.confirmPassword}
              onChange={(e) => updateCreateField('confirmPassword', e.target.value)}
              error={createFieldErrors.confirmPassword}
              required
              disabled={isCreating}
            />
          </form>
        </div>
      </AppModal>

      {/* Enable / Disable Admin Modal */}
      <AppModal
        open={statusTarget !== null}
        onClose={() => {
          if (!isUpdatingStatus) {
            setStatusTarget(null);
            setStatusError(null);
          }
        }}
        closeOnBackdrop={!isUpdatingStatus}
        eyebrow="CONFIRM STATUS CHANGE"
        title={
          statusTarget
            ? `${statusTarget.active ? 'Disable' : 'Enable'} "${statusTarget.username}"?`
            : 'Update Account Status'
        }
        footer={
          <>
            <AppButton
              variant="secondary"
              disabled={isUpdatingStatus}
              onClick={() => {
                setStatusTarget(null);
                setStatusError(null);
              }}
            >
              Cancel
            </AppButton>
            <AppButton
              variant={statusTarget?.active ? 'danger' : 'primary'}
              loading={isUpdatingStatus}
              disabled={isUpdatingStatus}
              onClick={() => void handleConfirmStatusChange()}
            >
              {isUpdatingStatus
                ? 'Updating...'
                : statusTarget?.active
                  ? 'Disable Account'
                  : 'Enable Account'}
            </AppButton>
          </>
        }
      >
        <div className="ds-form">
          {statusError && (
            <AppAlert tone="danger" title="Status Update Failed">
              {statusError}
            </AppAlert>
          )}
          <p style={{ margin: 0, fontSize: '0.92rem', color: 'var(--ink-secondary)', lineHeight: 1.6 }}>
            {statusTarget?.active ? (
              <>
                Disabling <strong>{statusTarget.username}</strong> immediately prevents them from
                signing in to the admin console.
              </>
            ) : (
              <>
                Enabling <strong>{statusTarget?.username}</strong> restores their sign-in access
                with role <strong>{statusTarget?.role}</strong>.
              </>
            )}
          </p>
        </div>
      </AppModal>
    </div>
  );
};

export default AdminAccountsPage;
