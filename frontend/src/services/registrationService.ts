import { postJson } from './apiClient';

export interface ParticipantRegistrationRequest {
  fullName: string;
  email: string;
  phone: string;
  department: string;
  password: string;
}

export interface TeamRegistrationRequest {
  teamName: string;
  collegeName: string;
  leader: ParticipantRegistrationRequest;
  members: ParticipantRegistrationRequest[];
}

export interface TeamRegistrationResponse {
  teamRegistrationId: string;
  teamName: string;
  message: string;
  participantCount: number;
}

export async function registerTeam(
  payload: TeamRegistrationRequest
): Promise<TeamRegistrationResponse> {
  return postJson<TeamRegistrationRequest, TeamRegistrationResponse>(
    '/api/v1/public/registration',
    payload
  );
}
