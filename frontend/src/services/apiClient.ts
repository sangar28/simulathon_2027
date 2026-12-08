const DEFAULT_API_BASE_URL = 'http://localhost:8080';
const DEFAULT_TIMEOUT_MS = 30000;

export interface ApiErrorPayload {
  timestamp?: string;
  status?: number;
  error?: string;
  message?: string;
  path?: string;
  validationErrors?: Record<string, string>;
}

export class ApiClientError extends Error {
  readonly status: number;
  readonly validationErrors?: Record<string, string>;
  readonly isNetworkError: boolean;
  readonly retryAfterSeconds?: number;

  constructor(
    message: string,
    status: number,
    validationErrors?: Record<string, string>,
    isNetworkError = false,
    retryAfterSeconds?: number
  ) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.validationErrors = validationErrors;
    this.isNetworkError = isNetworkError;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

export interface ApiRequestOptions<TBody = unknown> {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: TBody;
  token?: string | null;
  signal?: AbortSignal;
  skipUnauthorizedHandler?: boolean;
}

type UnauthorizedHandler = () => void;
let unauthorizedHandler: UnauthorizedHandler | null = null;

export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): () => void {
  unauthorizedHandler = handler;
  return () => {
    if (unauthorizedHandler === handler) {
      unauthorizedHandler = null;
    }
  };
}

export function getApiBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL;
  const raw =
    typeof configured === 'string' && configured.trim().length > 0
      ? configured.trim()
      : DEFAULT_API_BASE_URL;
  return raw.replace(/\/+$/, '');
}

export async function requestJson<TResponse, TBody = undefined>(
  path: string,
  options: ApiRequestOptions<TBody> = {}
): Promise<TResponse> {
  const {
    method = 'GET',
    body,
    token,
    signal: callerSignal,
    skipUnauthorizedHandler = false,
  } = options;

  const url = `${getApiBaseUrl()}${path}`;
  const controller = new AbortController();
  const timeoutId = window.setTimeout(() => controller.abort(), DEFAULT_TIMEOUT_MS);

  const onCallerAbort = () => controller.abort();
  if (callerSignal) {
    if (callerSignal.aborted) {
      window.clearTimeout(timeoutId);
      controller.abort();
    } else {
      callerSignal.addEventListener('abort', onCallerAbort, { once: true });
    }
  }

  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });
  } catch (err) {
    window.clearTimeout(timeoutId);
    callerSignal?.removeEventListener('abort', onCallerAbort);

    if (err instanceof DOMException && err.name === 'AbortError') {
      if (callerSignal?.aborted) {
        throw new ApiClientError('Request cancelled.', 0, undefined, true);
      }
      throw new ApiClientError(
        'Request timed out while contacting the server. Please try again.',
        0,
        undefined,
        true
      );
    }

    throw new ApiClientError(
      'Unable to connect to the server. Please check your network connection and try again.',
      0,
      undefined,
      true
    );
  }

  window.clearTimeout(timeoutId);
  callerSignal?.removeEventListener('abort', onCallerAbort);

  let parsedBody: ApiErrorPayload | TResponse | null = null;
  try {
    const text = await response.text();
    if (text.trim().length > 0) {
      parsedBody = JSON.parse(text) as ApiErrorPayload | TResponse;
    }
  } catch {
    parsedBody = null;
  }

  if (!response.ok) {
    const errorPayload = (parsedBody ?? {}) as ApiErrorPayload;

    if (response.status === 401 && token && !skipUnauthorizedHandler && unauthorizedHandler) {
      unauthorizedHandler();
    }

    const retryHeader = response.headers.get('Retry-After');
    const retryAfterSeconds =
      retryHeader && /^\d+$/.test(retryHeader.trim()) ? Number(retryHeader.trim()) : undefined;

    const fallbackMessage =
      response.status === 401
        ? 'Your authentication session is missing or expired. Please sign in again.'
        : response.status === 403
          ? 'You do not have permission to perform this action.'
          : response.status === 429
            ? 'Too many attempts. Please wait a moment and try again.'
            : response.status >= 500
              ? 'An unexpected server error occurred. Please try again.'
              : 'Request failed. Please review your details and try again.';

    throw new ApiClientError(
      errorPayload.message || fallbackMessage,
      response.status,
      errorPayload.validationErrors,
      false,
      retryAfterSeconds
    );
  }

  return parsedBody as TResponse;
}

export async function getJson<TResponse>(
  path: string,
  options: Omit<ApiRequestOptions<never>, 'method' | 'body'> = {}
): Promise<TResponse> {
  return requestJson<TResponse>(path, { ...options, method: 'GET' });
}

export async function postJson<TRequest, TResponse>(
  path: string,
  payload: TRequest,
  options: Omit<ApiRequestOptions<TRequest>, 'method' | 'body'> = {}
): Promise<TResponse> {
  return requestJson<TResponse, TRequest>(path, {
    ...options,
    method: 'POST',
    body: payload,
  });
}
