export interface FieldViolation {
  readonly field: string;
  readonly code: string;
  readonly message: string;
}

export interface ProblemDetails {
  readonly type?: string;
  readonly title?: string;
  readonly status: number;
  readonly detail?: string;
  readonly code: string;
  readonly errors?: readonly FieldViolation[];
  /** Cảnh báo cần xác nhận của `409 WARNINGS_NOT_ACKNOWLEDGED` (BR-09). */
  readonly warnings?: readonly FieldViolation[];
  readonly requestId?: string;
}

export function isProblemDetails(value: unknown): value is ProblemDetails {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  const obj = value as Record<string, unknown>;
  return typeof obj['status'] === 'number' && typeof obj['code'] === 'string';
}

export function parseProblemDetails(raw: unknown, fallbackStatus = 500): ProblemDetails {
  if (isProblemDetails(raw)) {
    return raw;
  }
  if (typeof raw === 'object' && raw !== null) {
    const obj = raw as Record<string, unknown>;
    const status = typeof obj['status'] === 'number' ? obj['status'] : fallbackStatus;
    const code = typeof obj['code'] === 'string' ? obj['code'] : statusToDefaultCode(status);
    const title = typeof obj['title'] === 'string' ? obj['title'] : undefined;
    const detail = typeof obj['detail'] === 'string' ? obj['detail'] : undefined;
    const requestId = typeof obj['requestId'] === 'string' ? obj['requestId'] : undefined;
    const rawErrors = Array.isArray(obj['errors']) ? obj['errors'] : undefined;
    const errors = rawErrors
      ?.filter((item): item is Record<string, unknown> => typeof item === 'object' && item !== null)
      .map((item) => ({
        field: typeof item['field'] === 'string' ? item['field'] : '',
        code: typeof item['code'] === 'string' ? item['code'] : 'INVALID',
        message: typeof item['message'] === 'string' ? item['message'] : '',
      }));
    return {
      status,
      code,
      ...(title !== undefined ? { title } : {}),
      ...(detail !== undefined ? { detail } : {}),
      ...(requestId !== undefined ? { requestId } : {}),
      ...(errors !== undefined ? { errors } : {}),
    };
  }
  return {
    status: fallbackStatus,
    code: statusToDefaultCode(fallbackStatus),
  };
}

function statusToDefaultCode(status: number): string {
  switch (status) {
    case 400:
      return 'MALFORMED_REQUEST';
    case 401:
      return 'UNAUTHENTICATED';
    case 403:
      return 'FORBIDDEN';
    case 404:
      return 'NOT_FOUND';
    case 409:
      return 'VERSION_CONFLICT';
    case 422:
      return 'VALIDATION_FAILED';
    case 429:
      return 'RATE_LIMITED';
    default:
      return 'INTERNAL_ERROR';
  }
}

export class ApiError extends Error {
  readonly problem: ProblemDetails;

  constructor(problem: ProblemDetails) {
    super(problem.title ?? problem.detail ?? problem.code);
    this.name = 'ApiError';
    this.problem = problem;
  }

  get status(): number {
    return this.problem.status;
  }

  get code(): string {
    return this.problem.code;
  }

  get errors(): readonly FieldViolation[] {
    return this.problem.errors ?? [];
  }

  get warnings(): readonly FieldViolation[] {
    return this.problem.warnings ?? [];
  }
}
