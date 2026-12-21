import { accessToken, writeSession } from './session'

/** Erreur API portant le code métier RFC 7807 renvoyé par les services. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? ''

async function parseError(response: Response): Promise<ApiError> {
  try {
    const body = (await response.json()) as { code?: string; detail?: string; title?: string }
    return new ApiError(
      response.status,
      body.code ?? `HTTP_${response.status}`,
      body.detail ?? body.title ?? response.statusText,
    )
  } catch {
    return new ApiError(response.status, `HTTP_${response.status}`, response.statusText)
  }
}

export async function request<T>(
  path: string,
  init: RequestInit & { anonymous?: boolean } = {},
): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.body) {
    headers.set('Content-Type', 'application/json')
  }
  if (!init.anonymous) {
    const token = accessToken()
    if (token) {
      headers.set('Authorization', `Bearer ${token}`)
    }
  }

  const response = await fetch(`${BASE_URL}${path}`, { ...init, headers })
  if (response.status === 401 && !init.anonymous) {
    writeSession(null)
    window.location.assign('/login')
    throw new ApiError(401, 'UNAUTHENTICATED', 'Session expirée')
  }
  if (!response.ok) {
    throw await parseError(response)
  }
  if (response.status === 204) {
    return undefined as T
  }
  return (await response.json()) as T
}

export const http = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) }),
  put: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: 'PUT', body: body === undefined ? undefined : JSON.stringify(body) }),
  delete: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
}
