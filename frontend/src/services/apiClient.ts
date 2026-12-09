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

export type AuthScope = 'participant' | 'admin';

export type UnauthorizedHandler = () => void;

export interface ApiRequestOptions<TBody = unknown> {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: TBody;
  token?: string | null;
  signal?: AbortSignal;
  skipUnauthorizedHandler?: boolean;
  authScope?: AuthScope;
  onUnauthorized?: UnauthorizedHandler;
}

export interface DownloadBlobOptions {
  token?: string | null;
  signal?: AbortSignal;
  skipUnauthorizedHandler?: boolean;
  authScope?: AuthScope;
  onUnauthorized?: UnauthorizedHandler;
  accept?: string;
}

export interface BlobDownloadResult {
  blob: Blob;
  filename: string | null;
  contentType: string | null;
}

const unauthorizedHandlers: Partial<Record<AuthScope, UnauthorizedHandler | null>> = {};

export function setScopedUnauthorizedHandler(
  scope: AuthScope,
  handler: UnauthorizedHandler | null
): () => void {
  unauthorizedHandlers[scope] = handler;
  return () => {
    if (unauthorizedHandlers[scope] === handler) {
      unauthorizedHandlers[scope] = null;
    }
  };
}

/**
 * Registers the default participant-scoped 401 handler (preserved for existing AuthContext).
 */
export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): () => void {
  return setScopedUnauthorizedHandler('participant', handler);
}

export function getApiBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL;
  const raw =
    typeof configured === 'string' && configured.trim().length > 0
      ? configured.trim()
      : DEFAULT_API_BASE_URL;
  return raw.replace(/\/+$/, '');
}

function resolveUnauthorizedCallback(
  authScope: AuthScope,
  override?: UnauthorizedHandler
): UnauthorizedHandler | undefined {
  if (override) {
    return override;
  }
  return unauthorizedHandlers[authScope] ?? undefined;
}

function parseContentDispositionFilename(headerValue: string | null): string | null {
  if (!headerValue) {
    return null;
  }

  const utf8Match = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(headerValue);
  if (utf8Match?.[1]) {
    try {
      return decodeURIComponent(utf8Match[1].trim().replace(/^"|"$/g, ''));
    } catch {
      return utf8Match[1].trim().replace(/^"|"$/g, '');
    }
  }

  const quotedMatch = /filename\s*=\s*"([^"]+)"/i.exec(headerValue);
  if (quotedMatch?.[1]) {
    return quotedMatch[1].trim();
  }

  const unquotedMatch = /filename\s*=\s*([^;]+)/i.exec(headerValue);
  if (unquotedMatch?.[1]) {
    return unquotedMatch[1].trim().replace(/^"|"$/g, '');
  }

  return null;
}

async function parseErrorPayload(response: Response): Promise<ApiErrorPayload> {
  try {
    const text = await response.text();
    if (text.trim().length > 0) {
      return JSON.parse(text) as ApiErrorPayload;
    }
  } catch {
    // Non-JSON error body; fall back to HTTP status messages
  }
  return {};
}

async function throwApiErrorFromResponse(
  response: Response,
  token: string | null | undefined,
  skipUnauthorizedHandler: boolean,
  authScope: AuthScope,
  onUnauthorized?: UnauthorizedHandler
): Promise<never> {
  const errorPayload = await parseErrorPayload(response);

  if (response.status === 401 && token && !skipUnauthorizedHandler) {
    const callback = resolveUnauthorizedCallback(authScope, onUnauthorized);
    callback?.();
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

interface ExecuteFetchParams {
  path: string;
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  headers: Record<string, string>;
  body?: BodyInit;
  callerSignal?: AbortSignal;
}

async function executeFetch({
  path,
  method,
  headers,
  body,
  callerSignal,
}: ExecuteFetchParams): Promise<Response> {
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

  try {
    return await fetch(url, {
      method,
      headers,
      body,
      signal: controller.signal,
    });
  } catch (err) {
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
  } finally {
    window.clearTimeout(timeoutId);
    callerSignal?.removeEventListener('abort', onCallerAbort);
  }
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
    authScope = 'participant',
    onUnauthorized,
  } = options;

  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  if (body !== undefined && !isFormData) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const requestBody: BodyInit | undefined =
    body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body);

  const response = await executeFetch({
    path,
    method,
    headers,
    body: requestBody,
    callerSignal,
  });

  if (!response.ok) {
    await throwApiErrorFromResponse(
      response,
      token,
      skipUnauthorizedHandler,
      authScope,
      onUnauthorized
    );
  }

  if (response.status === 204 || response.status === 205) {
    return undefined as TResponse;
  }

  let parsedBody: TResponse | null = null;
  try {
    const text = await response.text();
    if (text.trim().length > 0) {
      parsedBody = JSON.parse(text) as TResponse;
    }
  } catch {
    parsedBody = null;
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

export async function putJson<TRequest, TResponse>(
  path: string,
  payload: TRequest,
  options: Omit<ApiRequestOptions<TRequest>, 'method' | 'body'> = {}
): Promise<TResponse> {
  return requestJson<TResponse, TRequest>(path, {
    ...options,
    method: 'PUT',
    body: payload,
  });
}

export async function patchJson<TRequest, TResponse>(
  path: string,
  payload: TRequest,
  options: Omit<ApiRequestOptions<TRequest>, 'method' | 'body'> = {}
): Promise<TResponse> {
  return requestJson<TResponse, TRequest>(path, {
    ...options,
    method: 'PATCH',
    body: payload,
  });
}

export async function deleteJson<TResponse = void>(
  path: string,
  options: Omit<ApiRequestOptions<never>, 'method' | 'body'> = {}
): Promise<TResponse> {
  return requestJson<TResponse>(path, {
    ...options,
    method: 'DELETE',
  });
}

export async function postFormData<TResponse>(
  path: string,
  formData: FormData,
  options: Omit<ApiRequestOptions<FormData>, 'method' | 'body'> = {}
): Promise<TResponse> {
  return requestJson<TResponse, FormData>(path, {
    ...options,
    method: 'POST',
    body: formData,
  });
}

export async function downloadBlob(
  path: string,
  options: DownloadBlobOptions = {}
): Promise<BlobDownloadResult> {
  const {
    token,
    signal: callerSignal,
    skipUnauthorizedHandler = false,
    authScope = 'participant',
    onUnauthorized,
    accept = '*/*',
  } = options;

  const headers: Record<string, string> = {
    Accept: accept,
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await executeFetch({
    path,
    method: 'GET',
    headers,
    callerSignal,
  });

  if (!response.ok) {
    await throwApiErrorFromResponse(
      response,
      token,
      skipUnauthorizedHandler,
      authScope,
      onUnauthorized
    );
  }

  const blob = await response.blob();
  const contentType = response.headers.get('Content-Type');
  const filename = parseContentDispositionFilename(response.headers.get('Content-Disposition'));

  return {
    blob,
    filename,
    contentType,
  };
}
