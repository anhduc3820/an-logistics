import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './generated/schema.js';
import { ApiError, parseProblemDetails, type ProblemDetails } from './problem.js';

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

export interface ApiClientOptions {
  readonly baseUrl?: string;
  readonly fetch?: typeof globalThis.fetch;
  readonly readCookie?: (name: string) => string | undefined;
  readonly generateRequestId?: () => string;
  readonly onUnauthorized?: (problem: ProblemDetails) => void;
}

export function readBrowserCookie(name: string): string | undefined {
  if (typeof document === 'undefined' || !document.cookie) {
    return undefined;
  }
  const encodedName = `${encodeURIComponent(name)}=`;
  const parts = document.cookie.split(';');
  for (const part of parts) {
    const trimmed = part.trim();
    if (trimmed.startsWith(encodedName)) {
      return decodeURIComponent(trimmed.slice(encodedName.length));
    }
  }
  return undefined;
}

function defaultRequestId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `${String(Date.now())}-${Math.random().toString(16).slice(2)}`;
}

export function createApiClient(options: ApiClientOptions = {}) {
  const readCookie = options.readCookie ?? readBrowserCookie;
  const generateRequestId = options.generateRequestId ?? defaultRequestId;

  const client = createClient<paths>({
    baseUrl: options.baseUrl ?? '',
    credentials: 'include',
    ...(options.fetch !== undefined ? { fetch: options.fetch } : {}),
  });

  const middleware: Middleware = {
    onRequest({ request }) {
      if (!request.headers.has('X-Request-Id')) {
        request.headers.set('X-Request-Id', generateRequestId());
      }
      if (MUTATING_METHODS.has(request.method.toUpperCase())) {
        const xsrf = readCookie('XSRF-TOKEN');
        if (xsrf && !request.headers.has('X-XSRF-TOKEN')) {
          request.headers.set('X-XSRF-TOKEN', xsrf);
        }
      }
      return request;
    },
    async onResponse({ response }) {
      if (response.status === 401 && options.onUnauthorized) {
        let body: unknown;
        try {
          body = await response.clone().json();
        } catch {
          body = null;
        }
        options.onUnauthorized(parseProblemDetails(body, 401));
      }
      return response;
    },
  };

  client.use(middleware);
  return client;
}

export type ApiClient = ReturnType<typeof createApiClient>;

/** Giải gói phản hồi từ openapi-fetch; ném {@link ApiError} chuẩn hoá Problem Details nếu có lỗi. */
export function unwrapResponse<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.error !== undefined || !result.response.ok) {
    throw new ApiError(parseProblemDetails(result.error, result.response.status));
  }
  return result.data as T;
}
