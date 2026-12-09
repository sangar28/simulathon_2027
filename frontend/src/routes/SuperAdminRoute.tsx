import React from 'react';
import { Link, Outlet } from 'react-router-dom';
import { ArrowLeft, ShieldAlert } from 'lucide-react';
import { AppAlert, AppBadge, AppCard, AppSectionHeader } from '../components/ui';
import { useAdminAuth } from '../context/AdminAuthContext';

export const SuperAdminRoute: React.FC = () => {
  const { isSuperAdmin } = useAdminAuth();

  if (!isSuperAdmin) {
    return (
      <div className="portal-stack">
        <AppCard variant="surface" accent="magenta" padding="lg">
          <AppSectionHeader
            eyebrow="ACCESS RESTRICTED"
            title="Super Admin Authorization Required"
            subtitle="Only SUPER_ADMIN accounts can view or manage administrator accounts."
            headingAs="h2"
            actions={
              <AppBadge tone="danger" icon={<ShieldAlert size={12} />}>
                SUPER_ADMIN ONLY
              </AppBadge>
            }
          />

          <div style={{ marginTop: '20px' }}>
            <AppAlert tone="danger" title="Permission Denied">
              Your current administrator account has the standard ADMIN role and cannot access
              admin account management.
            </AppAlert>
          </div>

          <div style={{ marginTop: '20px' }}>
            <Link to="/admin" className="btn-secondary btn-sm ds-btn ds-focusable">
              <ArrowLeft size={14} />
              <span>Return to Overview</span>
            </Link>
          </div>
        </AppCard>
      </div>
    );
  }

  return <Outlet />;
};

export default SuperAdminRoute;
