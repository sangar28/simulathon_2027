import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { AppPageLayout } from '../../components/layout';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppModal,
  AppSectionHeader,
  AppSelect,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';

export interface PortalPlaceholderPageProps {
  eyebrow: string;
  title: string;
  subtitle: string;
  badgeText: string;
  badgeTone?: AppBadgeTone;
  routePath: string;
  navItems?: Array<{ label: string; to: string; end?: boolean }>;
}

export const PortalPlaceholderPage: React.FC<PortalPlaceholderPageProps> = ({
  eyebrow,
  title,
  subtitle,
  badgeText,
  badgeTone = 'blue',
  routePath,
  navItems = [
    { label: 'Public Site', to: '/', end: true },
    { label: 'Register', to: '/register' },
    { label: 'Login', to: '/login' },
    { label: 'Participant', to: '/participant' },
    { label: 'Admin', to: '/admin' },
  ],
}) => {
  const [previewModalOpen, setPreviewModalOpen] = useState(false);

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
      <div className="portal-stack">
        <AppCard variant="surface" accent="blue" padding="lg">
          <AppSectionHeader
            eyebrow={eyebrow}
            title={title}
            subtitle={subtitle}
            headingAs="h1"
            actions={
              <AppBadge tone={badgeTone} dot>
                {badgeText}
              </AppBadge>
            }
          />

          <div style={{ marginTop: '24px' }}>
            <AppAlert tone="info" title="Design System Route Reserved">
              This route is reserved for upcoming implementation using the unified THIRAN 2027
              design system. No registration, authentication, or backend API calls are enabled here yet.
            </AppAlert>
          </div>

          <div className="portal-grid-2" style={{ marginTop: '24px' }}>
            <AppCard variant="panel" accent="amber" padding="md">
              <AppSpecTable
                rows={[
                  { label: 'Reserved Path', value: routePath, mono: true },
                  { label: 'Theme Reference', value: 'THIRAN 2027 · SIMULATHON', mono: true },
                  { label: 'UI Foundation', value: 'Shared CSS tokens & UI primitives' },
                ]}
              />
            </AppCard>

            <AppCard variant="panel" accent="magenta" padding="md">
              <div className="ds-form">
                <AppInput
                  label="Sample Design System Input"
                  placeholder="TH27-SIM-0001"
                  hint="MONOSPACE HINT"
                  readOnly
                />
                <AppSelect
                  label="Sample Select Control"
                  value=""
                  onChange={() => {}}
                  placeholder="Select option (preview)"
                  options={[{ value: 'preview', label: 'Unified Portal Component' }]}
                />
                <AppButton variant="secondary" size="sm" onClick={() => setPreviewModalOpen(true)}>
                  Preview Shared Modal
                </AppButton>
              </div>
            </AppCard>
          </div>
        </AppCard>
      </div>

      <AppModal
        open={previewModalOpen}
        onClose={() => setPreviewModalOpen(false)}
        eyebrow="SHARED MODAL COMPONENT"
        title="THIRAN 2027 Design System"
        footer={
          <AppButton variant="primary" size="sm" onClick={() => setPreviewModalOpen(false)}>
            Close
          </AppButton>
        }
      >
        <p style={{ margin: 0, color: 'var(--ink-secondary)', lineHeight: 1.6 }}>
          All public, participant, and admin modals share the exact same translucent backdrop,
          surface card, typography, and button tokens.
        </p>
      </AppModal>
    </AppPageLayout>
  );
};
