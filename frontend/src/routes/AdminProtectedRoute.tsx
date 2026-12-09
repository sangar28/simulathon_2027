import React from 'react';
import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { AppPageLayout } from '../components/layout';
import { AppBadge, AppCard, AppSectionHeader } from '../components/ui';
import { isValidAdminProfile, useAdminAuth } from '../context/AdminAuthContext';

export const AdminProtectedRoute: React.FC = () => {
  const { isLoading, isAuthenticated, profile } = useAdminAuth();
  const location = useLocation();

  if (isLoading) {
    return (
      <AppPageLayout
        navbar={{
          navItems: [{ label: 'Public Site', to: '/', end: true }],
        }}
      >
        <AppCard variant="surface" accent="blue" padding="lg">
          <AppSectionHeader
            eyebrow="ADMIN CONSOLE"
            title="Verifying admin session"
            subtitle="Checking your active administrator token with the backend."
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
            <span>Validating administrator credentials...</span>
          </div>
        </AppCard>
      </AppPageLayout>
    );
  }

  if (!isAuthenticated || !isValidAdminProfile(profile)) {
    return <Navigate to="/admin/login" replace state={{ from: location }} />;
  }

  return <Outlet />;
};
