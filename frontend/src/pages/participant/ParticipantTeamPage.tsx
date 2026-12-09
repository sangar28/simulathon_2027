import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Users } from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import { useAuth } from '../../context/AuthContext';

export const ParticipantTeamPage: React.FC = () => {
  const { participant, claims } = useAuth();

  const teamRegistrationId = participant?.teamRegistrationId ?? claims?.teamRegistrationId ?? '—';
  const teamName = participant?.teamName ?? '—';
  const collegeName = participant?.collegeName ?? '—';
  const activeRole = claims?.role ?? participant?.role ?? 'MEMBER';
  const roleLabel = activeRole === 'LEADER' ? 'Team Leader' : 'Team Member';
  const email = participant?.email ?? claims?.identifier ?? '—';

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="PARTICIPANT TEAM"
          title={teamName !== '—' ? teamName : 'Your Team'}
          subtitle="Verified registration summary and your participant profile for THIRAN 2027 SIMULATHON."
          headingAs="h1"
          actions={
            <AppBadge tone="blue" dot>
              {teamRegistrationId}
            </AppBadge>
          }
        />

        <div className="portal-grid-2" style={{ marginTop: '24px' }}>
          <AppCard
            variant="panel"
            accent="amber"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="REGISTRATION"
                title="Team Information"
                headingAs="h2"
              />
            }
          >
            <AppSpecTable
              rows={[
                { label: 'Team Registration ID', value: teamRegistrationId, mono: true },
                { label: 'Team Name', value: teamName },
                { label: 'College Name', value: collegeName },
                { label: 'Your Team Role', value: roleLabel },
              ]}
            />
          </AppCard>

          <AppCard
            variant="panel"
            accent="blue"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="MEMBER PROFILE"
                title="Signed-In Participant"
                headingAs="h2"
                actions={
                  <AppBadge tone={activeRole === 'LEADER' ? 'gold' : 'blue'} dot>
                    {roleLabel}
                  </AppBadge>
                }
              />
            }
          >
            <AppSpecTable
              rows={[
                { label: 'Full Name', value: participant?.fullName ?? '—' },
                { label: 'Department', value: participant?.department ?? '—' },
                { label: 'Email Address', value: email, mono: true },
                { label: 'Role', value: roleLabel },
              ]}
            />
          </AppCard>
        </div>

        <div style={{ marginTop: '24px' }}>
          <AppCard
            variant="panel"
            accent="magenta"
            padding="md"
            header={
              <AppSectionHeader
                eyebrow="ROSTER"
                title="Team Leader & Members"
                subtitle="Confirmed team participants available in your portal session."
                headingAs="h2"
                actions={<Users size={18} color="var(--brand-blue)" aria-hidden="true" />}
              />
            }
          >
            <div className="ds-table-wrap">
              <table className="ds-table">
                <thead>
                  <tr>
                    <th>Participant</th>
                    <th>Department</th>
                    <th>Email</th>
                    <th>Role</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>
                      <div style={{ fontWeight: 600, color: 'var(--ink-primary)' }}>
                        {participant?.fullName ?? '—'}
                      </div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                        Signed-in account
                      </div>
                    </td>
                    <td>{participant?.department ?? '—'}</td>
                    <td className="mono">{email}</td>
                    <td>
                      <AppBadge tone={activeRole === 'LEADER' ? 'gold' : 'blue'}>
                        {roleLabel}
                      </AppBadge>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div style={{ marginTop: '18px' }}>
              <AppAlert tone="info" title="Full Team Directory Coming Soon">
                {activeRole === 'LEADER'
                  ? 'You are signed in as the Team Leader. Fellow team member details will be available here once team directory synchronization is added to the participant portal.'
                  : 'You are signed in as a Team Member. Your Team Leader and fellow team member details will be available here once team directory synchronization is added to the participant portal.'}
              </AppAlert>
            </div>
          </AppCard>
        </div>

        <div style={{ marginTop: '20px' }}>
          <Link to="/participant" className="inline-link ds-focusable">
            <ArrowLeft size={15} />
            <span>Back to Overview</span>
          </Link>
        </div>
      </AppCard>
    </div>
  );
};

export default ParticipantTeamPage;
