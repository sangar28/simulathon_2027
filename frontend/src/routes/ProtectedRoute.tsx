import React from 'react';
import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { AppPageLayout } from '../components/layout';
import { AppBadge, AppCard, AppSectionHeader } from '../components/ui';
import { isValidParticipantClaims, useAuth } from '../context/AuthContext';

export const ProtectedRoute: React.FC = () => {
  const { isLoading, isAuthenticated, claims } = useAuth();
  const location = useLocation();

  if (isLoading) {
    return (
      <AppPageLayout
        navbar={{
          navItems: [
            { label: 'Public Site', to: '/', end: true },
            { label: 'Login', to: '/login', end: true },
          ],
        }}
      >
        <AppCard variant="surface" accent="blue" padding="lg">
          <AppSectionHeader
            eyebrow="PARTICIPANT PORTAL"
            title="Loading your portal"
            subtitle="Please wait a moment while we prepare your workspace."
            headingAs="h1"
            actions={
              <AppBadge tone="blue" dot>
                LOADING
              </AppBadge>
            }
          />
          <div
            role="status"
            aria-live="polite"
            style={{
              marginTop: '24px',
              display: 'inline-flex',
              alignItems: 'center',
              gap: '10px',
              color: 'var(--ink-secondary)',
              fontSize: '0.92rem',
            }}
          >
            <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
            <span>Signing you into your workspace...</span>
          </div>
        </AppCard>
      </AppPageLayout>
    );
  }

  if (!isAuthenticated || !isValidParticipantClaims(claims)) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  return <Outlet />;
};
