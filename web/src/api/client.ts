import { accessToken, readSession, writeSession } from './session'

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

/**
 * Les jetons d'acces vivent 30 minutes : on tente un renouvellement silencieux
 * avant de considerer la session perdue. Un seul refresh est en cours a la fois,
 * sinon deux appels concurrents consommeraient le meme refresh token.
 */
let refreshInFlight: Promise<boolean> | null = null

function tryRefresh(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      const stored = readSession()
      if (!stored?.refreshToken) {
        return false
      }
      try {
        const response = await fetch(`${BASE_URL}/api/v1/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
          body: JSON.stringify({ refreshToken: stored.refreshToken }),
        })
        if (!response.ok) {
          return false
        }
        writeSession((await response.json()) as { accessToken: string; refreshToken: string })
        return true
      } catch {
        return false
      } finally {
        refreshInFlight = null
      }
    })()
  }
  return refreshInFlight
}

function buildHeaders(init: RequestInit, withAuth: boolean): Headers {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.body) {
    headers.set('Content-Type', 'application/json')
  }
  if (withAuth) {
    const token = accessToken()
    if (token) {
      headers.set('Authorization', `Bearer ${token}`)
    }
  }
  return headers
}

export async function request<T>(
  path: string,
  init: RequestInit & { anonymous?: boolean } = {},
): Promise<T> {
  const withAuth = !init.anonymous
  let response = await fetch(`${BASE_URL}${path}`, { ...init, headers: buildHeaders(init, withAuth) })

  if (response.status === 401 && withAuth && (await tryRefresh())) {
    response = await fetch(`${BASE_URL}${path}`, { ...init, headers: buildHeaders(init, withAuth) })
    if (response.ok) {
      return response.status === 204 ? (undefined as T) : ((await response.json()) as T)
    }
  }

  if (response.status === 401 && withAuth) {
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
  const payload = await response.json()
  // Spring Data serialise les pages en { value, Count } : le front manipule des tableaux.
  if (payload && typeof payload === 'object' && Array.isArray((payload as { value?: unknown }).value)) {
    return (payload as { value: unknown }).value as T
  }
  return payload as T
}

export const http = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) }),
  put: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: 'PUT', body: body === undefined ? undefined : JSON.stringify(body) }),
  delete: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
}
