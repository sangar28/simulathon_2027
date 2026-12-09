import { getJson, postJson } from './apiClient';
import type { AdminLoginRequest, AdminLoginResponse, AdminProfile } from '../types/admin';

export async function loginAdmin(
  username: string,
  password: string,
  signal?: AbortSignal
): Promise<AdminLoginResponse> {
  const payload: AdminLoginRequest = {
    username: username.trim(),
    password,
  };

  return postJson<AdminLoginRequest, AdminLoginResponse>(
    '/api/v1/public/auth/admin/login',
    payload,
    {
      signal,
      skipUnauthorizedHandler: true,
      authScope: 'admin',
    }
  );
}

export async function fetchAdminProfile(
  token: string,
  signal?: AbortSignal
): Promise<AdminProfile> {
  return getJson<AdminProfile>('/api/v1/admin/me', {
    token,
    signal,
    authScope: 'admin',
  });
}
