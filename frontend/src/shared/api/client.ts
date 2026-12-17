import { clearAuthSession, getAuthSession } from '@/shared/auth/authStore'
import { getFriendlyErrorMessage } from '@/shared/api/errorMessages'

export interface FieldValidationError {
  field: string
  message: string
}

export interface ApiErrorPayload {
  status: number
  code: string
  title: string
  detail: string
  errors?: FieldValidationError[]
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly title: string
  readonly detail: string
  readonly errors?: FieldValidationError[]

  constructor(payload: ApiErrorPayload) {
    super(getFriendlyErrorMessage(payload.code, payload.detail || payload.title))
    this.name = 'ApiError'
    this.status = payload.status
    this.code = payload.code
    this.title = payload.title
    this.detail = payload.detail
    this.errors = payload.errors
  }
}

interface RequestOptions {
  headers?: Record<string, string>
  idempotencyKey?: string
  basicAuthToken?: string
  skipAuthRedirect?: boolean
  signal?: AbortSignal
}

async function request<T>(
  method: string,
  path: string,
  body?: unknown,
  options: RequestOptions = {},
): Promise<T> {
  const headers: Record<string, string> = {
    Accept: 'application/json, application/problem+json',
    ...options.headers,
  }

  const session = getAuthSession()
  const authToken = options.basicAuthToken ?? session?.token
  if (authToken) {
    headers['Authorization'] = `Basic ${authToken}`
  }

  if (options.idempotencyKey) {
    headers['Idempotency-Key'] = options.idempotencyKey
  }

  // FormData keeps the browser-generated multipart boundary, so no Content-Type is set here.
  const isForm = body instanceof FormData
  if (body !== undefined && !isForm) {
    headers['Content-Type'] = 'application/json'
  }

  let response: Response
  try {
    response = await fetch(`/api/v1${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
      signal: options.signal,
    })
  } catch {
    throw new ApiError({
      status: 0,
      code: 'NETWORK_ERROR',
      title: 'Network Error',
      detail: 'Unable to reach PayLink API',
    })
  }

  if (response.status === 401 && !options.skipAuthRedirect) {
    clearAuthSession()
    const next = encodeURIComponent(window.location.pathname + window.location.search)
    if (!window.location.pathname.startsWith('/login')) {
      window.location.assign(`/login?next=${next}`)
    }
  }

  if (!response.ok) {
    let parsed: Partial<ApiErrorPayload> = {}
    try {
      parsed = (await response.json()) as Partial<ApiErrorPayload>
    } catch {
      // Non-JSON error body
    }
    throw new ApiError({
      status: response.status,
      code:
        parsed.code ??
        (response.status === 401
          ? 'UNAUTHENTICATED'
          : response.status === 403
            ? 'FORBIDDEN'
            : 'INTERNAL_ERROR'),
      title: parsed.title ?? response.statusText,
      detail: parsed.detail ?? response.statusText,
      errors: parsed.errors,
    })
  }

  if (response.status === 204) {
    return undefined as T
  }

  return (await response.json()) as T
}

export const apiClient = {
  get: <T>(path: string, options?: RequestOptions) => request<T>('GET', path, undefined, options),
  post: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>('POST', path, body, options),
  put: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>('PUT', path, body, options),
  postForm: <T>(path: string, form: FormData, options?: RequestOptions) =>
    request<T>('POST', path, form, options),
  patch: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>('PATCH', path, body, options),
  del: <T>(path: string, options?: RequestOptions) =>
    request<T>('DELETE', path, undefined, options),
  newIdempotencyKey: () => crypto.randomUUID(),
}
