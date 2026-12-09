import { getJson, putJson } from './apiClient';
import type {
  AdminPhaseUpsertRequest,
  CompetitionPhase,
  PhaseCode,
} from '../types/admin';

export async function listAdminPhases(
  token: string,
  signal?: AbortSignal
): Promise<CompetitionPhase[]> {
  return getJson<CompetitionPhase[]>('/api/v1/admin/phases', {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function upsertAdminPhase(
  phaseCode: PhaseCode,
  payload: AdminPhaseUpsertRequest,
  token: string,
  signal?: AbortSignal
): Promise<CompetitionPhase> {
  return putJson<AdminPhaseUpsertRequest, CompetitionPhase>(
    `/api/v1/admin/phases/${encodeURIComponent(phaseCode)}`,
    payload,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}
