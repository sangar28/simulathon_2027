import { BlobDownloadResult, downloadBlob, getJson } from './apiClient';
import type {
  AdminTeamDetailResponse,
  AdminTeamListResponse,
  TeamSortField,
} from '../types/admin';

export interface ListAdminTeamsParams {
  search?: string;
  college?: string;
  sortBy?: TeamSortField;
  sortDir?: 'ASC' | 'DESC';
  page?: number;
  size?: number;
}

export interface ExportAdminTeamsParams {
  search?: string;
  college?: string;
  sortBy?: TeamSortField;
  sortDir?: 'ASC' | 'DESC';
}

function buildTeamQueryString(params: ListAdminTeamsParams | ExportAdminTeamsParams): string {
  const searchParams = new URLSearchParams();
  if (params.search && params.search.trim().length > 0) {
    searchParams.set('search', params.search.trim());
  }
  if (params.college && params.college.trim().length > 0) {
    searchParams.set('college', params.college.trim());
  }
  if (params.sortBy) {
    searchParams.set('sortBy', params.sortBy);
  }
  if (params.sortDir) {
    searchParams.set('sortDir', params.sortDir);
  }
  if ('page' in params && typeof params.page === 'number') {
    searchParams.set('page', String(params.page));
  }
  if ('size' in params && typeof params.size === 'number') {
    searchParams.set('size', String(params.size));
  }

  const encoded = searchParams.toString();
  return encoded ? `?${encoded}` : '';
}

export async function listAdminTeams(
  token: string,
  params: ListAdminTeamsParams = {},
  signal?: AbortSignal
): Promise<AdminTeamListResponse> {
  const query = buildTeamQueryString(params);
  return getJson<AdminTeamListResponse>(`/api/v1/admin/teams${query}`, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function getAdminTeamDetail(
  teamId: string,
  token: string,
  signal?: AbortSignal
): Promise<AdminTeamDetailResponse> {
  return getJson<AdminTeamDetailResponse>(
    `/api/v1/admin/teams/${encodeURIComponent(teamId)}`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function exportAdminTeamsExcel(
  token: string,
  params: ExportAdminTeamsParams = {},
  signal?: AbortSignal
): Promise<BlobDownloadResult> {
  const query = buildTeamQueryString(params);
  return downloadBlob(`/api/v1/admin/teams/export${query}`, {
    token,
    signal,
    authScope: 'admin',
    accept: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });
}
