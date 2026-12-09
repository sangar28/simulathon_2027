import React from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  ArrowRight,
  Award,
  CheckCircle2,
  FileSpreadsheet,
  LucideIcon,
  Users,
} from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';

interface PlaceholderStatCard {
  label: string;
  value: string;
  note: string;
  accent: 'blue' | 'amber' | 'magenta';
  icon: LucideIcon;
}

const PLACEHOLDER_STATS: PlaceholderStatCard[] = [
  {
    label: 'Total Teams',
    value: '--',
    note: 'Placeholder metric — connects in Team Monitoring step.',
    accent: 'blue',
    icon: Users,
  },
  {
    label: 'Active Quizzes',
    value: '--',
    note: 'Placeholder metric — connects in Quiz Management step.',
    accent: 'amber',
    icon: FileSpreadsheet,
  },
  {
    label: 'Completed Attempts',
    value: '--',
    note: 'Placeholder metric — connects to Round 1 attempt data.',
    accent: 'blue',
    icon: CheckCircle2,
  },
  {
    label: 'Shortlisted Teams',
    value: '--',
    note: 'Placeholder metric — connects in Shortlisting step.',
    accent: 'magenta',
    icon: Award,
  },
];

export const AdminOverviewPage: React.FC = () => {
  const { admin, profile } = useAdminAuth();
  const activeUsername = profile?.identifier ?? admin?.username ?? 'Administrator';

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="ADMINISTRATION OVERVIEW"
          title={`Welcome, ${activeUsername}`}
          subtitle="Central command workspace for THIRAN 2027 SIMULATHON phases, Round 1 assessments, attempt monitoring, and Round 2 shortlisting."
          headingAs="h2"
          actions={
            <AppBadge tone="gold" dot>
              PLACEHOLDER DATA
            </AppBadge>
          }
        />

        <div style={{ marginTop: '20px' }}>
          <AppAlert tone="info" title="Overview Metrics Are Placeholders">
            Statistic cards and the recent activity panel currently display placeholder states. Live
            metrics will be wired sequentially as Phase Management, Quiz Management, Team
            Monitoring, and Shortlisting modules are implemented.
          </AppAlert>
        </div>
      </AppCard>

      <section aria-label="Placeholder Summary Statistics" className="admin-stat-grid">
        {PLACEHOLDER_STATS.map((stat) => {
          const IconComponent = stat.icon;
          return (
            <AppCard key={stat.label} variant="panel" accent={stat.accent} padding="md">
              <div className="admin-stat-card">
                <div className="admin-stat-top">
                  <span className="admin-stat-label">{stat.label}</span>
                  <div className="admin-stat-icon" aria-hidden="true">
                    <IconComponent size={18} />
                  </div>
                </div>
                <div className="admin-stat-value">{stat.value}</div>
                <div className="admin-stat-note">{stat.note}</div>
              </div>
            </AppCard>
          );
        })}
      </section>

      <div className="portal-grid-2">
        <AppCard
          variant="surface"
          accent="blue"
          padding="md"
          header={
            <AppSectionHeader
              eyebrow="AUDIT & EVENTS"
              title="Recent Activity"
              subtitle="Chronological administrative updates across phases, quizzes, and shortlists."
              headingAs="h3"
              actions={<AppBadge tone="neutral">EMPTY STATE</AppBadge>}
            />
          }
        >
          <div className="admin-empty-state" role="status">
            <div className="admin-empty-icon" aria-hidden="true">
              <Activity size={20} />
            </div>
            <h4 className="admin-empty-title">No recent activity available</h4>
            <p className="admin-empty-copy">
              Activity entries are not connected yet. Once competition phase updates, question
              imports, and Round 2 shortlist feeds are integrated, recent updates will appear here.
            </p>
          </div>
        </AppCard>

        <AppCard
          variant="surface"
          accent="amber"
          padding="md"
          header={
            <AppSectionHeader
              eyebrow="WORKSPACE ROUTES"
              title="Administration Modules"
              subtitle="Navigate directly to each reserved module route."
              headingAs="h3"
            />
          }
        >
          <AppSpecTable
            rows={[
              {
                label: 'Phase Management',
                value: (
                  <Link to="/admin/phases" className="inline-link ds-focusable">
                    <span>Open /admin/phases</span>
                    <ArrowRight size={14} />
                  </Link>
                ),
              },
              {
                label: 'Quiz Management',
                value: (
                  <Link to="/admin/quizzes" className="inline-link ds-focusable">
                    <span>Open /admin/quizzes</span>
                    <ArrowRight size={14} />
                  </Link>
                ),
              },
              {
                label: 'Team Monitoring',
                value: (
                  <Link to="/admin/teams" className="inline-link ds-focusable">
                    <span>Open /admin/teams</span>
                    <ArrowRight size={14} />
                  </Link>
                ),
              },
              {
                label: 'Shortlisting',
                value: (
                  <Link to="/admin/shortlisting" className="inline-link ds-focusable">
                    <span>Open /admin/shortlisting</span>
                    <ArrowRight size={14} />
                  </Link>
                ),
              },
            ]}
          />
        </AppCard>
      </div>
    </div>
  );
};

export default AdminOverviewPage;
