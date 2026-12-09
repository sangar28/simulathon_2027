import React, { useCallback, useEffect, useState } from 'react';
import {
  Building2,
  ChevronLeft,
  ChevronRight,
  Download,
  Eye,
  RefreshCw,
  UserCheck,
  Users,
} from 'lucide-react';
import { TeamDetailModal } from '../../components/admin/TeamDetailModal';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppSectionHeader,
  AppSelect,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import {
  exportAdminTeamsExcel,
  listAdminTeams,
} from '../../services/adminTeamMonitoringService';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminTeamListResponse,
  TeamPhaseEligibilityStatus,
  TeamSortField,
} from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

const PAGE_SIZE = 20;

const SORT_OPTIONS: Array<{ value: string; label: string }> = [
  { value: 'TEAM_REGISTRATION_ID:ASC', label: 'Registration ID (A → Z)' },
  { value: 'TEAM_REGISTRATION_ID:DESC', label: 'Registration ID (Z → A)' },
  { value: 'TEAM_NAME:ASC', label: 'Team Name (A → Z)' },
  { value: 'TEAM_NAME:DESC', label: 'Team Name (Z → A)' },
  { value: 'COLLEGE_NAME:ASC', label: 'College Name (A → Z)' },
  { value: 'CREATED_AT:DESC', label: 'Newest Registered First' },
  { value: 'CREATED_AT:ASC', label: 'Oldest Registered First' },
];

const ELIGIBILITY_TONE: Record<TeamPhaseEligibilityStatus, AppBadgeTone> = {
  NOT_ELIGIBLE: 'neutral',
  ELIGIBLE: 'blue',
  IN_PROGRESS: 'gold',
  SUBMITTED: 'blue',
  SHORTLISTED: 'success',
  REJECTED: 'danger',
  FINALIST: 'magenta',
  WINNER: 'gold',
};

export const AdminTeamsPage: React.FC = () => {
  const { accessToken } = useAdminAuth();

  const [searchInput, setSearchInput] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [selectedCollege, setSelectedCollege] = useState('');
  const [sortOption, setSortOption] = useState('TEAM_REGISTRATION_ID:ASC');
  const [page, setPage] = useState(0);

  const [data, setData] = useState<AdminTeamListResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [isExporting, setIsExporting] = useState(false);
  const [exportError, setExportError] = useState<string | null>(null);
  const [exportSuccess, setExportSuccess] = useState<string | null>(null);

  const [selectedTeamId, setSelectedTeamId] = useState<string | null>(null);

  // Debounce search input cleanly and reset pagination when query changes
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch((prev) => {
        if (prev !== searchInput.trim()) {
          setPage(0);
        }
        return searchInput.trim();
      });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const [sortBy, sortDir] = sortOption.split(':') as [TeamSortField, 'ASC' | 'DESC'];

  const loadTeams = useCallback(
    async (options: { backgroundRefresh?: boolean; signal?: AbortSignal } = {}) => {
      if (!accessToken) {
        setIsLoading(false);
        setIsRefreshing(false);
        return;
      }

      if (options.backgroundRefresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setLoadError(null);

      try {
        const result = await listAdminTeams(
          accessToken,
          {
            search: debouncedSearch || undefined,
            college: selectedCollege || undefined,
            sortBy,
            sortDir,
            page,
            size: PAGE_SIZE,
          },
          options.signal
        );
        setData(result);
      } catch (err) {
        if (options.signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        setLoadError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to load registered teams right now. Please try again.'
        );
      } finally {
        if (!options.signal?.aborted) {
          setIsLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [accessToken, debouncedSearch, selectedCollege, sortBy, sortDir, page]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadTeams({ signal: controller.signal });
    return () => controller.abort();
  }, [loadTeams]);

  const handleExportExcel = async () => {
    if (isExporting) return;
    if (!accessToken) {
      setExportError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    setIsExporting(true);
    setExportError(null);
    setExportSuccess(null);

    try {
      const result = await exportAdminTeamsExcel(accessToken, {
        search: debouncedSearch || undefined,
        college: selectedCollege || undefined,
        sortBy,
        sortDir,
      });

      const filename = result.filename || 'thiran-2027-registered-teams.xlsx';
      const objectUrl = window.URL.createObjectURL(result.blob);
      const link = document.createElement('a');
      link.href = objectUrl;
      link.download = filename;
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(objectUrl);

      setExportSuccess(`Exported "${filename}".`);
    } catch (err) {
      setExportError(
        err instanceof ApiClientError
          ? err.message
          : 'Failed to download the Excel export. Please try again.'
      );
    } finally {
      setIsExporting(false);
    }
  };

  const handleResetFilters = () => {
    setSearchInput('');
    setDebouncedSearch('');
    setSelectedCollege('');
    setSortOption('TEAM_REGISTRATION_ID:ASC');
    setPage(0);
  };

  const collegeOptions = [
    { value: '', label: 'All Colleges' },
    ...(data?.availableColleges ?? []).map((college) => ({
      value: college,
      label: college,
    })),
  ];

  const hasActiveFilters = Boolean(debouncedSearch || selectedCollege);
  const teams = data?.teams ?? [];
  const totalPages = data?.totalPages ?? 0;
  const filteredCount = data?.filteredTeamsCount ?? 0;
  const startEntry = filteredCount === 0 ? 0 : page * PAGE_SIZE + 1;
  const endEntry = Math.min(filteredCount, (page + 1) * PAGE_SIZE);

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="TEAM MONITORING"
          title="Registered Teams Directory"
          subtitle="Monitor registered intercollege teams, inspect complete participant rosters, filter by college, and export official spreadsheets."
          headingAs="h2"
          actions={
            <div className="admin-action-row">
              <AppButton
                variant="secondary"
                size="sm"
                loading={isRefreshing}
                disabled={isLoading || isRefreshing}
                leftIcon={<RefreshCw size={14} />}
                onClick={() => void loadTeams({ backgroundRefresh: true })}
              >
                {isRefreshing ? 'Refreshing...' : 'Refresh'}
              </AppButton>
              <AppButton
                variant="primary"
                size="sm"
                loading={isExporting}
                disabled={isExporting}
                leftIcon={<Download size={14} />}
                onClick={() => void handleExportExcel()}
              >
                {isExporting ? 'Exporting Excel...' : 'Download Excel (.xlsx)'}
              </AppButton>
            </div>
          }
        />

        {exportSuccess && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert tone="success" title="Export Complete" onDismiss={() => setExportSuccess(null)}>
              {exportSuccess}
            </AppAlert>
          </div>
        )}

        {exportError && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert tone="danger" title="Export Failed" onDismiss={() => setExportError(null)}>
              {exportError}
            </AppAlert>
          </div>
        )}

        {loadError && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert tone="danger" title="Failed to load teams">
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: '12px',
                  flexWrap: 'wrap',
                }}
              >
                <span>{loadError}</span>
                <AppButton variant="secondary" size="sm" onClick={() => void loadTeams()}>
                  Retry
                </AppButton>
              </div>
            </AppAlert>
          </div>
        )}
      </AppCard>

      {/* Summary KPIs from live API data */}
      <section aria-label="Registration Summary" className="portal-grid-3">
        <AppCard variant="panel" accent="blue" padding="md">
          <div className="admin-stat-card">
            <div className="admin-stat-top">
              <span className="admin-stat-label">Total Registered Teams</span>
              <div className="admin-stat-icon" aria-hidden="true">
                <Users size={18} />
              </div>
            </div>
            <div className="admin-stat-value">
              {data ? data.totalRegisteredTeams : '—'}
            </div>
            <div className="admin-stat-note">Verified teams saved in database</div>
          </div>
        </AppCard>

        <AppCard variant="panel" accent="amber" padding="md">
          <div className="admin-stat-card">
            <div className="admin-stat-top">
              <span className="admin-stat-label">Total Participants</span>
              <div className="admin-stat-icon" aria-hidden="true">
                <UserCheck size={18} />
              </div>
            </div>
            <div className="admin-stat-value">
              {data ? data.totalParticipants : '—'}
            </div>
            <div className="admin-stat-note">Registered leaders and members</div>
          </div>
        </AppCard>

        <AppCard variant="panel" accent="magenta" padding="md">
          <div className="admin-stat-card">
            <div className="admin-stat-top">
              <span className="admin-stat-label">Colleges Represented</span>
              <div className="admin-stat-icon" aria-hidden="true">
                <Building2 size={18} />
              </div>
            </div>
            <div className="admin-stat-value">
              {data ? data.totalColleges : '—'}
            </div>
            <div className="admin-stat-note">Distinct participating institutions</div>
          </div>
        </AppCard>
      </section>

      {/* Search, College Filter & Sort Controls */}
      <AppCard variant="surface" accent="blue" padding="md">
        <div className="portal-grid-3">
          <AppInput
            name="search"
            label="Search Teams"
            placeholder="Team name or TH27-SIM-0001..."
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />

          <AppSelect
            name="college"
            label="Filter by College"
            options={collegeOptions}
            value={selectedCollege}
            onChange={(e) => {
              setSelectedCollege(e.target.value);
              setPage(0);
            }}
          />

          <AppSelect
            name="sort"
            label="Sort Order"
            options={SORT_OPTIONS}
            value={sortOption}
            onChange={(e) => {
              setSortOption(e.target.value);
              setPage(0);
            }}
          />
        </div>

        <div className="admin-toolbar" style={{ marginTop: '14px' }}>
          <span style={{ fontSize: '0.84rem', color: 'var(--ink-secondary)' }}>
            {filteredCount === 0
              ? 'No matching teams'
              : `Showing ${startEntry}–${endEntry} of ${filteredCount} team(s)`}
          </span>

          {hasActiveFilters && (
            <AppButton variant="ghost" size="sm" onClick={handleResetFilters}>
              Clear Search &amp; Filters
            </AppButton>
          )}
        </div>
      </AppCard>

      {/* Team Directory Table */}
      {isLoading ? (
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
            <span>Loading registered teams...</span>
          </div>
        </AppCard>
      ) : teams.length === 0 ? (
        <AppCard variant="surface" accent="amber" padding="lg">
          <div className="admin-empty-state" role="status">
            <div className="admin-empty-icon" aria-hidden="true">
              <Users size={20} />
            </div>
            <h3 className="admin-empty-title">
              {hasActiveFilters ? 'No teams match your current filters' : 'No teams registered yet'}
            </h3>
            <p className="admin-empty-copy">
              {hasActiveFilters
                ? 'Try clearing or adjusting your team search or college filter.'
                : 'Teams created via the registration portal will appear here automatically.'}
            </p>
            {hasActiveFilters && (
              <AppButton variant="secondary" size="sm" onClick={handleResetFilters}>
                Reset Filters
              </AppButton>
            )}
          </div>
        </AppCard>
      ) : (
        <AppCard variant="surface" accent="blue" padding="md">
          <div className="ds-table-wrap">
            <table className="ds-table">
              <thead>
                <tr>
                  <th>Registration ID</th>
                  <th>Team Name</th>
                  <th>College</th>
                  <th>Team Leader</th>
                  <th>Members</th>
                  <th>Status</th>
                  <th>Registered</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {teams.map((team) => (
                  <tr key={team.teamId}>
                    <td className="mono" style={{ fontWeight: 600 }}>
                      {team.teamRegistrationId}
                    </td>
                    <td style={{ fontWeight: 600 }}>{team.teamName}</td>
                    <td>{team.collegeName}</td>
                    <td>
                      <div style={{ fontWeight: 500 }}>{team.leaderName ?? '—'}</div>
                      {team.leaderEmail && (
                        <div className="mono" style={{ fontSize: '0.76rem', color: 'var(--ink-muted)' }}>
                          {team.leaderEmail}
                        </div>
                      )}
                    </td>
                    <td className="mono">{team.memberCount}</td>
                    <td>
                      {team.round1Status ? (
                        <AppBadge tone={ELIGIBILITY_TONE[team.round1Status]} dot>
                          {team.round1Status}
                        </AppBadge>
                      ) : (
                        <AppBadge tone="neutral">REGISTERED</AppBadge>
                      )}
                    </td>
                    <td className="mono">{formatDateTimeDisplay(team.registeredAt)}</td>
                    <td>
                      <AppButton
                        variant="secondary"
                        size="sm"
                        leftIcon={<Eye size={14} />}
                        onClick={() => setSelectedTeamId(team.teamId)}
                      >
                        View
                      </AppButton>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {totalPages > 1 && (
            <div
              className="admin-toolbar"
              style={{
                marginTop: '16px',
                paddingTop: '14px',
                borderTop: '1px solid var(--border-light)',
              }}
            >
              <span className="mono" style={{ fontSize: '0.8rem', color: 'var(--ink-secondary)' }}>
                Page {page + 1} of {totalPages}
              </span>

              <div className="admin-action-row">
                <AppButton
                  variant="secondary"
                  size="sm"
                  disabled={page === 0 || isRefreshing}
                  leftIcon={<ChevronLeft size={14} />}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </AppButton>
                <AppButton
                  variant="secondary"
                  size="sm"
                  disabled={page + 1 >= totalPages || isRefreshing}
                  rightIcon={<ChevronRight size={14} />}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </AppButton>
              </div>
            </div>
          )}
        </AppCard>
      )}

      <TeamDetailModal
        open={selectedTeamId !== null}
        teamId={selectedTeamId}
        onClose={() => setSelectedTeamId(null)}
      />
    </div>
  );
};

export default AdminTeamsPage;
