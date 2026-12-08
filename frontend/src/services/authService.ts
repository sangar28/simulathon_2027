import { getJson, postJson } from './apiClient';

export type ParticipantRole = 'LEADER' | 'MEMBER';

export interface ParticipantLoginRequest {
  teamRegistrationId: string;
  email: string;
  password: string;
}

export interface ParticipantSummaryDto {
  id: string;
  fullName: string;
  email: string;
  department: string;
  role: ParticipantRole;
  teamId: string;
  teamRegistrationId: string;
  teamName: string;
  collegeName: string;
}

export interface ParticipantLoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInMs: number;
  participant: ParticipantSummaryDto;
}

export interface AuthenticatedParticipantClaims {
  id: string;
  accountType: string;
  role: string;
  teamId: string;
  teamRegistrationId: string;
  identifier: string;
}

export async function loginParticipant(
  payload: ParticipantLoginRequest,
  signal?: AbortSignal
): Promise<ParticipantLoginResponse> {
  return postJson<ParticipantLoginRequest, ParticipantLoginResponse>(
    '/api/v1/public/auth/participant/login',
    payload,
    {
      signal,
      skipUnauthorizedHandler: true,
    }
  );
}

export async function fetchParticipantProfile(
  accessToken: string,
  signal?: AbortSignal
): Promise<AuthenticatedParticipantClaims> {
  return getJson<AuthenticatedParticipantClaims>('/api/v1/participant/me', {
    token: accessToken,
    signal,
  });
}
