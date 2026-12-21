import { decodeClaims, readSession } from '../api/session'
import type { Role } from '../api/types'

interface Claims {
  sub?: string
}

/** Identifiant de l'utilisateur courant lu dans le JWT, sans appel réseau. */
export function currentUserId(): string | null {
  const token = readSession()?.accessToken
  if (!token) {
    return null
  }
  return decodeClaims<Claims>(token)?.sub ?? null
}

/**
 * Le JWT porte les rôles préfixés par `ROLE_` (contrat Spring Security) ;
 * le front manipule les noms simples.
 */
export function normalizeRoles(raw: readonly string[] | undefined): Role[] {
  return (raw ?? []).map((role) => (role.startsWith('ROLE_') ? role.slice(5) : role)) as Role[]
}
