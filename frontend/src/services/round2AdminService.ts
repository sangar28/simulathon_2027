import {
  downloadBlob,
  getJson,
  postJson,
  putJson,
  type BlobDownloadResult,
} from './apiClient';
import type {
  AdminShortlistDecisionRequest,
  AdminShortlistDecisionResponse,
  AdminShortlistHistoryEntry,
} from '../types/admin';
import type {
  AdminRound2TeamDetail,
  AdminRound2TeamListResponse,
  EvaluationCriteriaVersion,
  Round2Policy,
  SaveEvaluationRequest,
  SubmissionEvaluation,
  UpdateEvaluationCriteriaRequest,
  UpdateRound2PolicyRequest,
} from '../types/round2';

const BASE = '/api/v1/admin/round-2';

export interface AdminRound2SubmissionsQuery {
  search?: string;
  college?: string;
  submissionStatus?: string;
  shortlistStatus?: string;
  page?: number;
  size?: number;
}

export async function getAdminRound2Policy(
  token: string,
  signal?: AbortSignal
): Promise<Round2Policy> {
  return getJson<Round2Policy>(`${BASE}/policy`, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function updateAdminRound2Policy(
  payload: UpdateRound2PolicyRequest,
  token: string
): Promise<Round2Policy> {
  return putJson<UpdateRound2PolicyRequest, Round2Policy>(`${BASE}/policy`, payload, {
    token,
    authScope: 'admin',
  });
}

export async function getAdminRound2Criteria(
  token: string,
  signal?: AbortSignal
): Promise<EvaluationCriteriaVersion> {
  return getJson<EvaluationCriteriaVersion>(`${BASE}/criteria`, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function listAdminRound2CriteriaVersions(
  token: string,
  signal?: AbortSignal
): Promise<EvaluationCriteriaVersion[]> {
  return getJson<EvaluationCriteriaVersion[]>(`${BASE}/criteria/versions`, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function updateAdminRound2Criteria(
  payload: UpdateEvaluationCriteriaRequest,
  token: string
): Promise<EvaluationCriteriaVersion> {
  return putJson<UpdateEvaluationCriteriaRequest, EvaluationCriteriaVersion>(
    `${BASE}/criteria`,
    payload,
    {
      token,
      authScope: 'admin',
    }
  );
}

export async function listAdminRound2Submissions(
  query: AdminRound2SubmissionsQuery,
  token: string,
  signal?: AbortSignal
): Promise<AdminRound2TeamListResponse> {
  const params = new URLSearchParams();
  if (query.search?.trim()) params.set('search', query.search.trim());
  if (query.college?.trim()) params.set('college', query.college.trim());
  if (query.submissionStatus && query.submissionStatus !== 'ALL') {
    params.set('submissionStatus', query.submissionStatus);
  }
  if (query.shortlistStatus && query.shortlistStatus !== 'ALL') {
    params.set('shortlistStatus', query.shortlistStatus);
  }
  params.set('page', String(query.page ?? 0));
  params.set('size', String(query.size ?? 25));

  return getJson<AdminRound2TeamListResponse>(`${BASE}/submissions?${params.toString()}`, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function getAdminRound2TeamDetail(
  teamId: string,
  token: string,
  signal?: AbortSignal
): Promise<AdminRound2TeamDetail> {
  return getJson<AdminRound2TeamDetail>(
    `${BASE}/submissions/teams/${encodeURIComponent(teamId)}`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function saveAdminRound2Evaluation(
  teamId: string,
  payload: SaveEvaluationRequest,
  token: string
): Promise<SubmissionEvaluation> {
  return postJson<SaveEvaluationRequest, SubmissionEvaluation>(
    `${BASE}/submissions/teams/${encodeURIComponent(teamId)}/evaluate`,
    payload,
    {
      token,
      authScope: 'admin',
    }
  );
}

export async function shortlistRound2TeamForRound3(
  teamId: string,
  payload: AdminShortlistDecisionRequest,
  token: string
): Promise<AdminShortlistDecisionResponse> {
  return postJson<AdminShortlistDecisionRequest, AdminShortlistDecisionResponse>(
    `${BASE}/submissions/teams/${encodeURIComponent(teamId)}/shortlist`,
    payload,
    {
      token,
      authScope: 'admin',
    }
  );
}

export async function getRound2TeamShortlistHistory(
  teamId: string,
  token: string,
  signal?: AbortSignal
): Promise<AdminShortlistHistoryEntry[]> {
  return getJson<AdminShortlistHistoryEntry[]>(
    `${BASE}/submissions/teams/${encodeURIComponent(teamId)}/shortlist-history`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function downloadAdminRound2File(
  teamId: string,
  fileId: string,
  inline: boolean,
  token: string,
  signal?: AbortSignal
): Promise<BlobDownloadResult> {
  return downloadBlob(
    `${BASE}/submissions/teams/${encodeURIComponent(teamId)}/files/${encodeURIComponent(fileId)}/download?inline=${inline ? 'true' : 'false'}`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function downloadAdminRound2TeamZip(
  teamId: string,
  token: string,
  signal?: AbortSignal
): Promise<BlobDownloadResult> {
  return downloadBlob(
    `${BASE}/submissions/teams/${encodeURIComponent(teamId)}/files/archive`,
    {
      token,
      signal,
      authScope: 'admin',
      accept: 'application/zip',
    }
  );
}

export async function exportRound3ShortlistedExcel(
  token: string,
  signal?: AbortSignal
): Promise<BlobDownloadResult> {
  return downloadBlob(`${BASE}/shortlisted/export`, {
    token,
    signal,
    authScope: 'admin',
    accept: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });
}
