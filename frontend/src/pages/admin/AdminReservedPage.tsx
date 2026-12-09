import React from 'react';
import { useLocation } from 'react-router-dom';
import { LogOut, ShieldCheck } from 'lucide-react';
import { AppPageLayout } from '../../components/layout';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';

export const AdminReservedPage: React.FC = () => {
  const { admin, profile, expiresAt, logout } = useAdminAuth();
  const location = useLocation();

  const activeUsername = profile?.identifier ?? admin?.username ?? 'Administrator';
  const activeRole = profile?.role ?? admin?.role ?? 'ADMIN';

  return (
    <AppPageLayout
      navbar={{
        navItems: [
          { label: 'Admin Entry', to: '/admin', end: true },
          { label: 'Public Site', to: '/', end: true },
        ],
        rightSlot: (
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <AppBadge tone="blue" dot className="portal-nav-hide-mobile">
              {activeUsername}
            </AppBadge>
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
            eyebrow="ADMIN CONSOLE"
            title={`Signed in as ${activeUsername}`}
            subtitle="Protected administrator session verified via /api/v1/admin/me. Dashboard modules will be added in the next implementation steps."
            headingAs="h1"
            actions={
              <AppBadge tone="success" icon={<ShieldCheck size={13} />}>
                ADMIN VERIFIED
              </AppBadge>
            }
          />

          <div style={{ marginTop: '24px' }}>
            <AppAlert tone="info" title="Admin Route Protection Active">
              This route is now guarded by AdminProtectedRoute and isolated in its own admin
              session context (`simulathon_admin_session`).
            </AppAlert>
          </div>

          <div style={{ marginTop: '24px' }}>
            <AppCard variant="panel" accent="amber" padding="md">
              <AppSpecTable
                rows={[
                  { label: 'Admin Username', value: activeUsername, mono: true },
                  { label: 'Account Type', value: profile?.accountType ?? 'ADMIN', mono: true },
                  { label: 'Assigned Role', value: activeRole, mono: true },
                  {
                    label: 'Session Expires At',
                    value: expiresAt ? new Date(expiresAt).toLocaleString() : '—',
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

export default AdminReservedPage;
