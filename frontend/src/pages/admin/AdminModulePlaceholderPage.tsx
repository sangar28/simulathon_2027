import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Wrench } from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';

export interface AdminModulePlaceholderPageProps {
  eyebrow: string;
  title: string;
  subtitle: string;
  routePath: string;
  plannedScope: string;
}

export const AdminModulePlaceholderPage: React.FC<AdminModulePlaceholderPageProps> = ({
  eyebrow,
  title,
  subtitle,
  routePath,
  plannedScope,
}) => {
  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow={eyebrow}
          title={title}
          subtitle={subtitle}
          headingAs="h2"
          actions={
            <AppBadge tone="neutral" icon={<Wrench size={12} />}>
              MODULE PENDING
            </AppBadge>
          }
        />

        <div style={{ marginTop: '20px' }}>
          <AppAlert tone="info" title="Module Shell Ready">
            This navigation route is protected by AdminProtectedRoute and rendered inside
            AdminLayout. Functionality for this module will be added in a subsequent step.
          </AppAlert>
        </div>

        <div style={{ marginTop: '24px' }}>
          <AppCard variant="panel" accent="amber" padding="md">
            <AppSpecTable
              rows={[
                { label: 'Active Route', value: routePath, mono: true },
                { label: 'Planned Scope', value: plannedScope },
                {
                  label: 'Navigation',
                  value: (
                    <Link to="/admin" className="inline-link ds-focusable">
                      <ArrowLeft size={14} />
                      <span>Return to Overview</span>
                    </Link>
                  ),
                },
              ]}
            />
          </AppCard>
        </div>
      </AppCard>
    </div>
  );
};

export default AdminModulePlaceholderPage;
