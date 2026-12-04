import { describe, expect, it, vi } from 'vitest';
import { ApiError, createApiClient, parseProblemDetails, unwrapResponse } from './index.js';

describe('@tms/api-client', () => {
  it('attaches X-Request-Id to every request and X-XSRF-TOKEN only to mutating requests', async () => {
    const captured: Request[] = [];
    const mockFetch: typeof globalThis.fetch = (input) => {
      const req = input instanceof Request ? input : new Request(input);
      captured.push(req);
      return Promise.resolve(
        new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      );
    };

    const client = createApiClient({
      baseUrl: 'https://tms.example.test',
      fetch: mockFetch,
      readCookie: (name) => (name === 'XSRF-TOKEN' ? 'csrf-token-123' : undefined),
      generateRequestId: () => 'req-fixed-01',
    });

    await client.GET('/api/v1/customers');
    await client.POST('/api/v1/customers', {
      body: { code: 'KH-01', name: 'Công ty Mẫu' },
    });

    expect(captured).toHaveLength(2);
    expect(captured[0]?.headers.get('X-Request-Id')).toBe('req-fixed-01');
    expect(captured[0]?.headers.get('X-XSRF-TOKEN')).toBeNull();
    expect(captured[1]?.headers.get('X-Request-Id')).toBe('req-fixed-01');
    expect(captured[1]?.headers.get('X-XSRF-TOKEN')).toBe('csrf-token-123');
  });

  it('invokes onUnauthorized and throws ApiError with parsed ProblemDetails on 401', async () => {
    const onUnauthorized = vi.fn();
    const problemBody = {
      status: 401,
      code: 'SESSION_REVOKED',
      title: 'Phiên đăng nhập đã bị thu hồi',
      requestId: 'req-401',
    };
    const mockFetch: typeof globalThis.fetch = () =>
      Promise.resolve(
        new Response(JSON.stringify(problemBody), {
          status: 401,
          headers: { 'Content-Type': 'application/problem+json' },
        }),
      );

    const client = createApiClient({
      baseUrl: 'https://tms.example.test',
      fetch: mockFetch,
      onUnauthorized,
    });

    const result = await client.GET('/api/v1/me');
    expect(onUnauthorized).toHaveBeenCalledWith(
      expect.objectContaining({ status: 401, code: 'SESSION_REVOKED' }),
    );
    expect(() => unwrapResponse(result)).toThrow(ApiError);
  });

  it('parses ProblemDetails with field errors and falls back cleanly on unknown payloads', () => {
    const parsed = parseProblemDetails(
      {
        status: 422,
        code: 'VALIDATION_FAILED',
        errors: [{ field: 'plate', code: 'INVALID_PLATE', message: 'Biển số không hợp lệ' }],
      },
      422,
    );
    expect(parsed.code).toBe('VALIDATION_FAILED');
    expect(parsed.errors).toHaveLength(1);
    expect(parsed.errors?.[0]?.field).toBe('plate');

    const fallback = parseProblemDetails('unexpected', 409);
    expect(fallback.status).toBe(409);
    expect(fallback.code).toBe('VERSION_CONFLICT');
  });
});
