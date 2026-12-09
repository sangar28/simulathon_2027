import { getJson, patchJson, postJson } from './apiClient';
import type {
  AdminAccount,
  CreateAdminRequest,
  UpdateAdminStatusRequest,
} from '../types/admin';

export async function listAdminAccounts(
  token: string,
  signal?: AbortSignal
): Promise<AdminAccount[]> {
  return getJson<AdminAccount[]>('/api/v1/admin/admins', {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function createAdminAccount(
  payload: CreateAdminRequest,
  token: string,
  signal?: AbortSignal
): Promise<AdminAccount> {
  return postJson<CreateAdminRequest, AdminAccount>('/api/v1/admin/admins', payload, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function updateAdminAccountStatus(
  adminId: string,
  active: boolean,
  token: string,
  signal?: AbortSignal
): Promise<AdminAccount> {
  return patchJson<UpdateAdminStatusRequest, AdminAccount>(
    `/api/v1/admin/admins/${encodeURIComponent(adminId)}/status`,
    { active },
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}
