import React, { useState } from 'react';
import { useLocation } from 'react-router-dom';
import { LogOut, RefreshCw } from 'lucide-react';
import { AppPageLayout } from '../../components/layout';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import { useAuth } from '../../context/AuthContext';
import { ApiClientError } from '../../services/apiClient';

export const ParticipantReservedPage: React.FC = () => {
  const { participant, claims, expiresAt, logout, refreshProfile } = useAuth();
  const location = useLocation();
  const [refreshing, setRefreshing] = useState(false);
  const [refreshStatus, setRefreshStatus] = useState<string | null>(null);
  const [refreshError, setRefreshError] = useState<string | null>(null);

  const handleRefresh = async () => {
    setRefreshing(true);
    setRefreshError(null);
    setRefreshStatus(null);
    try {
      const updated = await refreshProfile();
      if (updated) {
        setRefreshStatus('Session claims refreshed from /api/v1/participant/me.');
      }
    } catch (err) {
      if (err instanceof ApiClientError) {
        setRefreshError(err.message);
      } else {
        setRefreshError('Failed to refresh participant profile.');
      }
    } finally {
      setRefreshing(false);
    }
  };

  const navItems = [
    { label: 'Overview', to: '/participant', end: true },
    { label: 'Team', to: '/participant/team' },
    { label: 'Rounds', to: '/participant/rounds' },
    { label: 'Public Site', to: '/', end: true },
  ];

  const activeRole = claims?.role ?? participant?.role ?? 'MEMBER';
  const activeRegId = claims?.teamRegistrationId ?? participant?.teamRegistrationId ?? '';

  return (
    <AppPageLayout
      navbar={{
        navItems,
        rightSlot: (
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            {activeRegId && (
              <AppBadge tone="blue" dot className="portal-nav-hide-mobile">
                {activeRegId}
              </AppBadge>
            )}
            <AppButton
              variant="secondary"
              size="sm"
              leftIcon={<LogOut size={14} />}
              onClick={logout}
            >
              Log Out
            </AppButton>
          </div>
        ),
      }}
    >
      <div className="portal-stack">
        <AppCard
          variant="surface"
          accent="blue"
          padding="lg"
          navyFooter={
            <>
              <span style={{ fontSize: '0.84rem', color: '#cbd5e1' }}>
                Authenticated route: <span className="mono">{location.pathname}</span>
              </span>
              <span className="cad-card-footer-kicker">ROLE: {activeRole}</span>
            </>
          }
        >
          <AppSectionHeader
            eyebrow="PARTICIPANT PORTAL"
            title={
              participant?.fullName
                ? `Welcome, ${participant.fullName}`
                : 'Participant Workspace'
            }
            subtitle="Authenticated participant session verified via /api/v1/participant/me. Competition dashboard modules will be connected in the next milestone."
            headingAs="h1"
            actions={
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                <AppBadge tone={activeRole === 'LEADER' ? 'gold' : 'blue'} dot>
                  ROLE: {activeRole}
                </AppBadge>
                <AppButton
                  variant="secondary"
                  size="sm"
                  loading={refreshing}
                  leftIcon={<RefreshCw size={14} />}
                  onClick={handleRefresh}
                >
                  Refresh Session
                </AppButton>
              </div>
            }
          />

          {refreshStatus && (
            <div style={{ marginTop: '18px' }}>
              <AppAlert tone="success" onDismiss={() => setRefreshStatus(null)}>
                {refreshStatus}
              </AppAlert>
            </div>
          )}

          {refreshError && (
            <div style={{ marginTop: '18px' }}>
              <AppAlert tone="danger" onDismiss={() => setRefreshError(null)}>
                {refreshError}
              </AppAlert>
            </div>
          )}

          <div className="portal-grid-2" style={{ marginTop: '24px' }}>
            <AppCard
              variant="panel"
              accent="amber"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="LOGIN SUMMARY"
                  title="Participant & Team Details"
                  headingAs="h2"
                />
              }
            >
              <AppSpecTable
                rows={[
                  {
                    label: 'Team Registration ID',
                    value: participant?.teamRegistrationId ?? claims?.teamRegistrationId ?? '—',
                    mono: true,
                  },
                  { label: 'Team Name', value: participant?.teamName ?? '—' },
                  { label: 'College Name', value: participant?.collegeName ?? '—' },
                  { label: 'Full Name', value: participant?.fullName ?? '—' },
                  { label: 'Department', value: participant?.department ?? '—' },
                  {
                    label: 'Email',
                    value: participant?.email ?? claims?.identifier ?? '—',
                    mono: true,
                  },
                  { label: 'Role', value: activeRole, mono: true },
                ]}
              />
            </AppCard>

            <AppCard
              variant="panel"
              accent="magenta"
              padding="md"
              header={
                <AppSectionHeader
                  eyebrow="VALIDATED JWT CLAIMS (/ME)"
                  title="Session Verification"
                  headingAs="h2"
                />
              }
            >
              <AppSpecTable
                rows={[
                  { label: 'Account Type', value: claims?.accountType ?? '—', mono: true },
                  { label: 'Verified Role', value: claims?.role ?? '—', mono: true },
                  { label: 'Participant ID', value: claims?.id ?? '—', mono: true },
                  { label: 'Team ID', value: claims?.teamId ?? '—', mono: true },
                  { label: 'Identifier', value: claims?.identifier ?? '—', mono: true },
                  {
                    label: 'Session Expires',
                    value: expiresAt ? new Date(expiresAt).toISOString() : '—',
                    mono: true,
                  },
                ]}
              />
            </AppCard>
          </div>
        </AppCard>
      </div>
    </AppPageLayout>
  );
};
