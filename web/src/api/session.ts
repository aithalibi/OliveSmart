const TOKEN_KEY = 'olivesmart.session'

export interface StoredSession {
  accessToken: string
  refreshToken: string
}

export function readSession(): StoredSession | null {
  try {
    const raw = localStorage.getItem(TOKEN_KEY)
    return raw ? (JSON.parse(raw) as StoredSession) : null
  } catch {
    return null
  }
}

export function writeSession(session: StoredSession | null): void {
  if (session) {
    localStorage.setItem(TOKEN_KEY, JSON.stringify(session))
  } else {
    localStorage.removeItem(TOKEN_KEY)
  }
}

export function accessToken(): string | null {
  return readSession()?.accessToken ?? null
}

/**
 * Décode la charge utile d'un JWT sans vérifier sa signature : la passerelle
 * reste seule juge de la validité du jeton, le front s'en sert pour l'affichage.
 */
export function decodeClaims<T>(token: string): T | null {
  const parts = token.split('.')
  if (parts.length !== 3) {
    return null
  }
  try {
    const payload = parts[1].replace(/-/g, '+').replace(/_/g, '/')
    const decoded = decodeURIComponent(
      atob(payload)
        .split('')
        .map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
        .join(''),
    )
    return JSON.parse(decoded) as T
  } catch {
    return null
  }
}
