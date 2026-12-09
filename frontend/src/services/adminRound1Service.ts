import { getJson, postJson } from './apiClient';
import { normalizeTeamAttemptReviewResponse } from '../utils/adminReviewNormalizer';
import type {
  AdminQuizLeaderboardResponse,
  AdminShortlistDecisionRequest,
  AdminShortlistDecisionResponse,
  AdminShortlistHistoryEntry,
  AdminTeamAttemptReviewResponse,
  LeaderboardQualificationFilter,
  LeaderboardShortlistFilter,
  LeaderboardSortField,
  PhaseCode,
} from '../types/admin';

export interface QuizLeaderboardQueryParams {
  search?: string;
  college?: string;
  qualificationStatus?: LeaderboardQualificationFilter;
  shortlistDecision?: LeaderboardShortlistFilter;
  sortBy?: LeaderboardSortField;
  sortDir?: 'ASC' | 'DESC';
  page?: number;
  size?: number;
}

export async function getQuizLeaderboard(
  quizId: string,
  params: QuizLeaderboardQueryParams,
  token: string,
  signal?: AbortSignal
): Promise<AdminQuizLeaderboardResponse> {
  const query = new URLSearchParams();
  if (params.search && params.search.trim().length > 0) {
    query.set('search', params.search.trim());
  }
  if (params.college && params.college.trim().length > 0) {
    query.set('college', params.college.trim());
  }
  if (params.qualificationStatus && params.qualificationStatus !== 'ALL') {
    query.set('qualificationStatus', params.qualificationStatus);
  }
  if (params.shortlistDecision && params.shortlistDecision !== 'ALL') {
    query.set('shortlistDecision', params.shortlistDecision);
  }
  if (params.sortBy) {
    query.set('sortBy', params.sortBy);
  }
  if (params.sortDir) {
    query.set('sortDir', params.sortDir);
  }
  query.set('page', String(params.page ?? 0));
  query.set('size', String(params.size ?? 25));

  return getJson<AdminQuizLeaderboardResponse>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}/leaderboard?${query.toString()}`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function getTeamAttemptReview(
  quizId: string,
  teamId: string,
  token: string,
  signal?: AbortSignal
): Promise<AdminTeamAttemptReviewResponse> {
  const raw = await getJson<unknown>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}/teams/${encodeURIComponent(
      teamId
    )}/attempts`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
  return normalizeTeamAttemptReviewResponse(raw);
}

export async function applyTeamShortlistDecision(
  phaseCode: PhaseCode,
  teamId: string,
  payload: AdminShortlistDecisionRequest,
  token: string
): Promise<AdminShortlistDecisionResponse> {
  return postJson<AdminShortlistDecisionRequest, AdminShortlistDecisionResponse>(
    `/api/v1/admin/phases/${encodeURIComponent(phaseCode)}/teams/${encodeURIComponent(
      teamId
    )}/shortlist`,
    payload,
    {
      token,
      authScope: 'admin',
    }
  );
}

export async function getTeamShortlistHistory(
  phaseCode: PhaseCode,
  teamId: string,
  token: string,
  signal?: AbortSignal
): Promise<AdminShortlistHistoryEntry[]> {
  return getJson<AdminShortlistHistoryEntry[]>(
    `/api/v1/admin/phases/${encodeURIComponent(phaseCode)}/teams/${encodeURIComponent(
      teamId
    )}/shortlist-history`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function listPhaseShortlistHistory(
  phaseCode: PhaseCode,
  token: string,
  signal?: AbortSignal
): Promise<AdminShortlistHistoryEntry[]> {
  return getJson<AdminShortlistHistoryEntry[]>(
    `/api/v1/admin/phases/${encodeURIComponent(phaseCode)}/shortlist-history`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}
