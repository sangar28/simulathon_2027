import type { ParticipantLoginRequest } from '../services/authService';

export interface ParticipantLoginFormState {
  teamRegistrationId: string;
  email: string;
  password: string;
}

export type ParticipantLoginFieldErrors = Partial<Record<keyof ParticipantLoginFormState, string>>;

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const UTF8_ENCODER = new TextEncoder();
const BCRYPT_MAX_BYTES = 72;

export function getPasswordUtf8ByteLength(password: string): number {
  return UTF8_ENCODER.encode(password).length;
}

export function validateParticipantLoginForm(
  state: ParticipantLoginFormState
): ParticipantLoginFieldErrors {
  const errors: ParticipantLoginFieldErrors = {};

  if (!state.teamRegistrationId || state.teamRegistrationId.trim().length === 0) {
    errors.teamRegistrationId = 'Team registration ID is required';
  }

  const email = state.email.trim().toLowerCase();
  if (!email) {
    errors.email = 'Email is required';
  } else if (!EMAIL_REGEX.test(email)) {
    errors.email = 'Email must be valid';
  }

  if (!state.password || state.password.trim().length === 0) {
    errors.password = 'Password is required';
  } else if (getPasswordUtf8ByteLength(state.password) > BCRYPT_MAX_BYTES) {
    errors.password = 'Password must not exceed 72 UTF-8 bytes';
  }

  return errors;
}

export function toParticipantLoginRequest(
  state: ParticipantLoginFormState
): ParticipantLoginRequest {
  return {
    teamRegistrationId: state.teamRegistrationId.trim().toUpperCase(),
    email: state.email.trim().toLowerCase(),
    password: state.password,
  };
}
