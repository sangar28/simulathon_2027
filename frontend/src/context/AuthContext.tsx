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
import { ApiClientError, setUnauthorizedHandler } from '../services/apiClient';
import {
  AuthenticatedParticipantClaims,
  fetchParticipantProfile,
  loginParticipant,
  ParticipantLoginRequest,
  ParticipantSummaryDto,
} from '../services/authService';

const SESSION_STORAGE_KEY = 'simulathon_participant_session';
const MAX_TIMEOUT_MS = 2147483647;

interface StoredParticipantSession {
  accessToken: string;
  tokenType: string;
  expiresAt: number;
  participant: ParticipantSummaryDto;
  claims: AuthenticatedParticipantClaims | null;
}

export interface AuthContextValue {
  accessToken: string | null;
  expiresAt: number | null;
  participant: ParticipantSummaryDto | null;
  claims: AuthenticatedParticipantClaims | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  sessionMessage: string | null;
  clearSessionMessage: () => void;
  login: (request: ParticipantLoginRequest) => Promise<AuthenticatedParticipantClaims>;
  logout: () => void;
  refreshProfile: () => Promise<AuthenticatedParticipantClaims | null>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function isValidParticipantClaims(
  claims: AuthenticatedParticipantClaims | null | undefined
): claims is AuthenticatedParticipantClaims {
  if (!claims) return false;
  return (
    claims.accountType === 'PARTICIPANT' &&
    (claims.role === 'LEADER' || claims.role === 'MEMBER') &&
    Boolean(claims.id) &&
    Boolean(claims.teamId) &&
    Boolean(claims.teamRegistrationId) &&
    Boolean(claims.identifier)
  );
}

function readStoredSession(): StoredParticipantSession | null {
  try {
    const raw = window.sessionStorage.getItem(SESSION_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredParticipantSession>;
    if (
      typeof parsed.accessToken !== 'string' ||
      parsed.accessToken.trim().length === 0 ||
      typeof parsed.expiresAt !== 'number' ||
      !Number.isFinite(parsed.expiresAt) ||
      !parsed.participant
    ) {
      window.sessionStorage.removeItem(SESSION_STORAGE_KEY);
      return null;
    }
    return {
      accessToken: parsed.accessToken,
      tokenType: parsed.tokenType || 'Bearer',
      expiresAt: parsed.expiresAt,
      participant: parsed.participant,
      claims: parsed.claims ?? null,
    };
  } catch {
    try {
      window.sessionStorage.removeItem(SESSION_STORAGE_KEY);
    } catch {
      // Ignore storage access failures
    }
    return null;
  }
}

function writeStoredSession(session: StoredParticipantSession): void {
  try {
    window.sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(session));
  } catch {
    // Ignore storage quota or restricted-mode errors
  }
}

function removeStoredSession(): void {
  try {
    window.sessionStorage.removeItem(SESSION_STORAGE_KEY);
  } catch {
    // Ignore storage removal errors
  }
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const navigate = useNavigate();

  const [accessToken, setAccessToken] = useState<string | null>(null);
  const [expiresAt, setExpiresAt] = useState<number | null>(null);
  const [participant, setParticipant] = useState<ParticipantSummaryDto | null>(null);
  const [claims, setClaims] = useState<AuthenticatedParticipantClaims | null>(null);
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
      removeStoredSession();
      setAccessToken(null);
      setExpiresAt(null);
      setParticipant(null);
      setClaims(null);
      if (reason) {
        setSessionMessage(reason);
      }
    },
    [cancelPendingRequests]
  );

  // Register global 401 handler for authenticated requests
  useEffect(() => {
    return setUnauthorizedHandler(() => {
      clearSessionState('Your session has expired or is no longer valid. Please sign in again.');
    });
  }, [clearSessionState]);

  // Hydrate and verify existing sessionStorage token on mount / reload
  useEffect(() => {
    const stored = readStoredSession();
    if (!stored || stored.expiresAt <= Date.now()) {
      removeStoredSession();
      setIsLoading(false);
      return;
    }

    const epoch = ++sessionEpochRef.current;
    const controller = new AbortController();
    activeAbortControllerRef.current = controller;

    // Seed participant summary & token during verification; isLoading remains true until /me validates.
    setAccessToken(stored.accessToken);
    setExpiresAt(stored.expiresAt);
    setParticipant(stored.participant);

    fetchParticipantProfile(stored.accessToken, controller.signal)
      .then((verifiedClaims) => {
        if (sessionEpochRef.current !== epoch) return;
        if (!isValidParticipantClaims(verifiedClaims)) {
          clearSessionState('This account is not authorized for participant access.');
          return;
        }
        setClaims(verifiedClaims);
        writeStoredSession({
          ...stored,
          claims: verifiedClaims,
        });
      })
      .catch((err) => {
        if (sessionEpochRef.current !== epoch) return;
        if (err instanceof ApiClientError && err.status === 401) {
          clearSessionState('Your session has expired. Please sign in again.');
          return;
        }
        if (err instanceof ApiClientError && err.status === 403) {
          clearSessionState('This account is not authorized for participant access.');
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
      clearSessionState('Your session has expired. Please sign in again.');
      return;
    }

    const timeoutDelay = Math.min(remainingMs, MAX_TIMEOUT_MS);
    const timerId = window.setTimeout(() => {
      clearSessionState('Your session has expired. Please sign in again.');
    }, timeoutDelay);

    return () => window.clearTimeout(timerId);
  }, [accessToken, expiresAt, clearSessionState]);

  const login = useCallback(
    async (request: ParticipantLoginRequest): Promise<AuthenticatedParticipantClaims> => {
      const epoch = ++sessionEpochRef.current;
      cancelPendingRequests();
      const controller = new AbortController();
      activeAbortControllerRef.current = controller;
      setSessionMessage(null);

      try {
        const loginResponse = await loginParticipant(request, controller.signal);
        if (sessionEpochRef.current !== epoch) {
          throw new ApiClientError('Authentication request was superseded.', 0, undefined, true);
        }

        const nextExpiresAt = Date.now() + loginResponse.expiresInMs;
        if (!Number.isFinite(nextExpiresAt) || nextExpiresAt <= Date.now()) {
          throw new ApiClientError('Received an invalid session expiration.', 0);
        }

        // Persist provisional session so token & participant summary are available, then validate via /me
        writeStoredSession({
          accessToken: loginResponse.accessToken,
          tokenType: loginResponse.tokenType,
          expiresAt: nextExpiresAt,
          participant: loginResponse.participant,
          claims: null,
        });

        const verifiedClaims = await fetchParticipantProfile(
          loginResponse.accessToken,
          controller.signal
        );

        if (sessionEpochRef.current !== epoch) {
          throw new ApiClientError('Authentication request was cancelled.', 0, undefined, true);
        }

        if (!isValidParticipantClaims(verifiedClaims)) {
          clearSessionState();
          throw new ApiClientError(
            'This account is not authorized for participant access.',
            403
          );
        }

        writeStoredSession({
          accessToken: loginResponse.accessToken,
          tokenType: loginResponse.tokenType,
          expiresAt: nextExpiresAt,
          participant: loginResponse.participant,
          claims: verifiedClaims,
        });

        setAccessToken(loginResponse.accessToken);
        setExpiresAt(nextExpiresAt);
        setParticipant(loginResponse.participant);
        setClaims(verifiedClaims);

        return verifiedClaims;
      } catch (err) {
        if (sessionEpochRef.current === epoch) {
          removeStoredSession();
          setAccessToken(null);
          setExpiresAt(null);
          setParticipant(null);
          setClaims(null);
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

  const refreshProfile = useCallback(async (): Promise<AuthenticatedParticipantClaims | null> => {
    if (!accessToken || !expiresAt || expiresAt <= Date.now()) {
      clearSessionState('Your session has expired. Please sign in again.');
      return null;
    }

    const epoch = sessionEpochRef.current;
    cancelPendingRequests();
    const controller = new AbortController();
    activeAbortControllerRef.current = controller;

    try {
      const verifiedClaims = await fetchParticipantProfile(accessToken, controller.signal);
      if (sessionEpochRef.current !== epoch) return null;

      if (!isValidParticipantClaims(verifiedClaims)) {
        clearSessionState('This account is not authorized for participant access.');
        return null;
      }

      setClaims(verifiedClaims);
      if (participant) {
        writeStoredSession({
          accessToken,
          tokenType: 'Bearer',
          expiresAt,
          participant,
          claims: verifiedClaims,
        });
      }
      return verifiedClaims;
    } catch (err) {
      if (sessionEpochRef.current === epoch && err instanceof ApiClientError) {
        if (err.status === 401 || err.status === 403) {
          clearSessionState('Your session has expired or is unauthorized. Please sign in again.');
          return null;
        }
      }
      throw err;
    } finally {
      if (activeAbortControllerRef.current === controller) {
        activeAbortControllerRef.current = null;
      }
    }
  }, [accessToken, expiresAt, participant, cancelPendingRequests, clearSessionState]);

  const logout = useCallback(() => {
    clearSessionState();
    setSessionMessage(null);
    navigate('/', { replace: true });
  }, [clearSessionState, navigate]);

  const clearSessionMessage = useCallback(() => {
    setSessionMessage(null);
  }, []);

  const isAuthenticated = useMemo(() => {
    return (
      Boolean(accessToken) &&
      expiresAt !== null &&
      Date.now() < expiresAt &&
      isValidParticipantClaims(claims)
    );
  }, [accessToken, expiresAt, claims]);

  const value = useMemo<AuthContextValue>(
    () => ({
      accessToken,
      expiresAt,
      participant,
      claims,
      isLoading,
      isAuthenticated,
      sessionMessage,
      clearSessionMessage,
      login,
      logout,
      refreshProfile,
    }),
    [
      accessToken,
      expiresAt,
      participant,
      claims,
      isLoading,
      isAuthenticated,
      sessionMessage,
      clearSessionMessage,
      login,
      logout,
      refreshProfile,
    ]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
