import React, { Suspense } from 'react';
import { Outlet } from 'react-router-dom';
import { LogOut } from 'lucide-react';
import { AppPageLayout } from '../layout';
import { AppBadge, AppButton, AppCard } from '../ui';
import { useAuth } from '../../context/AuthContext';

const PARTICIPANT_NAV_ITEMS = [
  { label: 'Overview', to: '/participant', end: true },
  { label: 'Team', to: '/participant/team' },
  { label: 'Rounds', to: '/participant/rounds' },
  { label: 'Public Site', to: '/', end: true },
];

export const ParticipantLayout: React.FC = () => {
  const { participant, claims, logout } = useAuth();
  const activeRegId = claims?.teamRegistrationId ?? participant?.teamRegistrationId ?? '';

  return (
    <AppPageLayout
      navbar={{
        brandTo: '/participant',
        navItems: PARTICIPANT_NAV_ITEMS,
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
      <Suspense
        fallback={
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
              <span>Loading page...</span>
            </div>
          </AppCard>
        }
      >
        <Outlet />
      </Suspense>
    </AppPageLayout>
  );
};

export default ParticipantLayout;
