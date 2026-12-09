import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiClientError, setScopedUnauthorizedHandler } from '../services/apiClient';
import { fetchAdminProfile, loginAdmin } from '../services/adminAuthService';
import type { AdminProfile, AdminSummary } from '../types/admin';

const ADMIN_SESSION_STORAGE_KEY = 'simulathon_admin_session';
const MAX_TIMEOUT_MS = 2147483647;

interface StoredAdminSession {
  accessToken: string;
  tokenType: string;
  expiresAt: number;
  admin: AdminSummary;
  profile: AdminProfile | null;
}

export interface AdminAuthContextValue {
  accessToken: string | null;
  expiresAt: number | null;
  admin: AdminSummary | null;
  profile: AdminProfile | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  isSuperAdmin: boolean;
  sessionMessage: string | null;
  clearSessionMessage: () => void;
  login: (username: string, password: string) => Promise<AdminProfile>;
  logout: () => void;
  refreshProfile: () => Promise<AdminProfile | null>;
}

const AdminAuthContext = createContext<AdminAuthContextValue | null>(null);

export function isValidAdminProfile(
  profile: AdminProfile | null | undefined
): profile is AdminProfile {
  if (!profile) return false;
  return (
    profile.accountType === 'ADMIN' &&
    (profile.role === 'ADMIN' || profile.role === 'SUPER_ADMIN') &&
    Boolean(profile.id) &&
    Boolean(profile.identifier)
  );
}

function readStoredAdminSession(): StoredAdminSession | null {
  try {
    const raw = window.sessionStorage.getItem(ADMIN_SESSION_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredAdminSession>;
    if (
      typeof parsed.accessToken !== 'string' ||
      parsed.accessToken.trim().length === 0 ||
      typeof parsed.expiresAt !== 'number' ||
      !Number.isFinite(parsed.expiresAt) ||
      !parsed.admin
    ) {
      window.sessionStorage.removeItem(ADMIN_SESSION_STORAGE_KEY);
      return null;
    }
    return {
      accessToken: parsed.accessToken,
      tokenType: parsed.tokenType || 'Bearer',
      expiresAt: parsed.expiresAt,
      admin: parsed.admin,
      profile: parsed.profile ?? null,
    };
  } catch {
    try {
      window.sessionStorage.removeItem(ADMIN_SESSION_STORAGE_KEY);
    } catch {
      // Ignore storage access failures
    }
    return null;
  }
}

function writeStoredAdminSession(session: StoredAdminSession): void {
  try {
    window.sessionStorage.setItem(ADMIN_SESSION_STORAGE_KEY, JSON.stringify(session));
  } catch {
    // Ignore storage quota or restricted-mode errors
  }
}

function removeStoredAdminSession(): void {
  try {
    window.sessionStorage.removeItem(ADMIN_SESSION_STORAGE_KEY);
  } catch {
    // Ignore storage removal errors
  }
}

export const AdminAuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const navigate = useNavigate();

  const [accessToken, setAccessToken] = useState<string | null>(null);
  const [expiresAt, setExpiresAt] = useState<number | null>(null);
  const [admin, setAdmin] = useState<AdminSummary | null>(null);
  const [profile, setProfile] = useState<AdminProfile | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [sessionMessage, setSessionMessage] = useState<string | null>(null);

  const sessionEpochRef = useRef(0);
  const activeAbortControllerRef = useRef<AbortController | null>(null);

  const cancelPendingRequests = useCallback(() => {
    if (activeAbortControllerRef.current) {
      activeAbortControllerRef.current.abort();
      activeAbortControllerRef.current = null;
    }
  }, []);

  const clearSessionState = useCallback(
    (reason?: string) => {
      sessionEpochRef.current += 1;
      cancelPendingRequests();
      removeStoredAdminSession();
      setAccessToken(null);
      setExpiresAt(null);
      setAdmin(null);
      setProfile(null);
      if (reason) {
        setSessionMessage(reason);
      }
    },
    [cancelPendingRequests]
  );

  // Register admin-scoped 401 handler independently from participant AuthContext
  useEffect(() => {
    return setScopedUnauthorizedHandler('admin', () => {
      clearSessionState('Your admin session has expired or is no longer valid. Please sign in again.');
    });
  }, [clearSessionState]);

  // Restore and validate admin sessionStorage token via GET /api/v1/admin/me on mount
  useEffect(() => {
    const stored = readStoredAdminSession();
    if (!stored || stored.expiresAt <= Date.now()) {
      removeStoredAdminSession();
      setIsLoading(false);
      return;
    }

    const epoch = ++sessionEpochRef.current;
    const controller = new AbortController();
    activeAbortControllerRef.current = controller;

    setAccessToken(stored.accessToken);
    setExpiresAt(stored.expiresAt);
    setAdmin(stored.admin);

    fetchAdminProfile(stored.accessToken, controller.signal)
      .then((verifiedProfile) => {
        if (sessionEpochRef.current !== epoch) return;
        if (!isValidAdminProfile(verifiedProfile)) {
          clearSessionState('This account is not authorized for administrator access.');
          return;
        }
        setProfile(verifiedProfile);
        writeStoredAdminSession({
          ...stored,
          profile: verifiedProfile,
        });
      })
      .catch((err) => {
        if (sessionEpochRef.current !== epoch) return;
        if (err instanceof ApiClientError && err.status === 401) {
          clearSessionState('Your admin session has expired. Please sign in again.');
          return;
        }
        if (err instanceof ApiClientError && err.status === 403) {
          clearSessionState('This account is not authorized for administrator access.');
          return;
        }
        clearSessionState();
      })
      .finally(() => {
        if (sessionEpochRef.current === epoch) {
          setIsLoading(false);
        }
        if (activeAbortControllerRef.current === controller) {
          activeAbortControllerRef.current = null;
        }
      });

    return () => {
      controller.abort();
    };
  }, [clearSessionState]);

  // Automatic token expiration while app remains open
  useEffect(() => {
    if (!accessToken || expiresAt === null) return;

    const remainingMs = expiresAt - Date.now();
    if (remainingMs <= 0) {
      clearSessionState('Your admin session has expired. Please sign in again.');
      return;
    }

    const timeoutDelay = Math.min(remainingMs, MAX_TIMEOUT_MS);
    const timerId = window.setTimeout(() => {
      clearSessionState('Your admin session has expired. Please sign in again.');
    }, timeoutDelay);

    return () => window.clearTimeout(timerId);
  }, [accessToken, expiresAt, clearSessionState]);

  const login = useCallback(
    async (username: string, password: string): Promise<AdminProfile> => {
      const epoch = ++sessionEpochRef.current;
      cancelPendingRequests();
      const controller = new AbortController();
      activeAbortControllerRef.current = controller;
      setSessionMessage(null);

      try {
        const loginResponse = await loginAdmin(username, password, controller.signal);
        if (sessionEpochRef.current !== epoch) {
          throw new ApiClientError('Authentication request was superseded.', 0, undefined, true);
        }

        const nextExpiresAt = Date.now() + loginResponse.expiresInMs;
        if (!Number.isFinite(nextExpiresAt) || nextExpiresAt <= Date.now()) {
          throw new ApiClientError('Received an invalid session expiration.', 0);
        }

        const verifiedProfile = await fetchAdminProfile(
          loginResponse.accessToken,
          controller.signal
        );

        if (sessionEpochRef.current !== epoch) {
          throw new ApiClientError('Authentication request was cancelled.', 0, undefined, true);
        }

        if (!isValidAdminProfile(verifiedProfile)) {
          clearSessionState();
          throw new ApiClientError(
            'This account is not authorized for administrator access.',
            403
          );
        }

        writeStoredAdminSession({
          accessToken: loginResponse.accessToken,
          tokenType: loginResponse.tokenType,
          expiresAt: nextExpiresAt,
          admin: loginResponse.admin,
          profile: verifiedProfile,
        });

        setAccessToken(loginResponse.accessToken);
        setExpiresAt(nextExpiresAt);
        setAdmin(loginResponse.admin);
        setProfile(verifiedProfile);

        return verifiedProfile;
      } catch (err) {
        if (sessionEpochRef.current === epoch) {
          removeStoredAdminSession();
          setAccessToken(null);
          setExpiresAt(null);
          setAdmin(null);
          setProfile(null);
        }
        throw err;
      } finally {
        if (activeAbortControllerRef.current === controller) {
          activeAbortControllerRef.current = null;
        }
      }
    },
    [cancelPendingRequests, clearSessionState]
  );

  const refreshProfile = useCallback(async (): Promise<AdminProfile | null> => {
    if (!accessToken || !expiresAt || expiresAt <= Date.now()) {
      clearSessionState('Your admin session has expired. Please sign in again.');
      return null;
    }

    const epoch = sessionEpochRef.current;
    cancelPendingRequests();
    const controller = new AbortController();
    activeAbortControllerRef.current = controller;

    try {
      const verifiedProfile = await fetchAdminProfile(accessToken, controller.signal);
      if (sessionEpochRef.current !== epoch) return null;

      if (!isValidAdminProfile(verifiedProfile)) {
        clearSessionState('This account is not authorized for administrator access.');
        return null;
      }

      setProfile(verifiedProfile);
      if (admin) {
        writeStoredAdminSession({
          accessToken,
          tokenType: 'Bearer',
          expiresAt,
          admin,
          profile: verifiedProfile,
        });
      }
      return verifiedProfile;
    } catch (err) {
      if (sessionEpochRef.current === epoch && err instanceof ApiClientError) {
        if (err.status === 401 || err.status === 403) {
          clearSessionState('Your admin session has expired or is unauthorized. Please sign in again.');
          return null;
        }
      }
      throw err;
    } finally {
      if (activeAbortControllerRef.current === controller) {
        activeAbortControllerRef.current = null;
      }
    }
  }, [accessToken, expiresAt, admin, cancelPendingRequests, clearSessionState]);

  const logout = useCallback(() => {
    clearSessionState();
    setSessionMessage(null);
    navigate('/admin/login', { replace: true });
  }, [clearSessionState, navigate]);

  const clearSessionMessage = useCallback(() => {
    setSessionMessage(null);
  }, []);

  const isAuthenticated = useMemo(() => {
    return (
      Boolean(accessToken) &&
      expiresAt !== null &&
      Date.now() < expiresAt &&
      isValidAdminProfile(profile)
    );
  }, [accessToken, expiresAt, profile]);

  const isSuperAdmin = useMemo(() => {
    return isAuthenticated && (profile?.role === 'SUPER_ADMIN' || admin?.role === 'SUPER_ADMIN');
  }, [isAuthenticated, profile, admin]);

  const value = useMemo<AdminAuthContextValue>(
    () => ({
      accessToken,
      expiresAt,
      admin,
      profile,
      isLoading,
      isAuthenticated,
      isSuperAdmin,
      sessionMessage,
      clearSessionMessage,
      login,
      logout,
      refreshProfile,
    }),
    [
      accessToken,
      expiresAt,
      admin,
      profile,
      isLoading,
      isAuthenticated,
      isSuperAdmin,
      sessionMessage,
      clearSessionMessage,
      login,
      logout,
      refreshProfile,
    ]
  );

  return <AdminAuthContext.Provider value={value}>{children}</AdminAuthContext.Provider>;
};

export function useAdminAuth(): AdminAuthContextValue {
  const context = useContext(AdminAuthContext);
  if (!context) {
    throw new Error('useAdminAuth must be used within an AdminAuthProvider');
  }
  return context;
}
