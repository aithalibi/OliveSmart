import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react'
import { authApi, type LoginPayload, type RegisterPayload } from '../api/endpoints'
import { decodeClaims, readSession, writeSession } from '../api/session'
import type { TokenResponse, Role, Session } from '../api/types'
import { normalizeRoles } from './currentUser'

interface Claims {
  sub?: string
  email?: string
  name?: string
  roles?: string[]
  exp?: number
}

interface AuthState {
  session: Session | null
  loading: boolean
  login: (payload: LoginPayload) => Promise<Session>
  register: (payload: RegisterPayload) => Promise<Session>
  logout: () => void
  /** Recharge le profil apres une modification de roles, sans reconnexion. */
  refreshSession: () => Promise<void>
  hasRole: (...roles: Role[]) => boolean
}

const AuthContext = createContext<AuthState | null>(null)

function toSession(tokens: TokenResponse): Session {
  const claims = decodeClaims<Claims>(tokens.accessToken) ?? {}
  const user = tokens.user
  return {
    accessToken: tokens.accessToken,
    refreshToken: tokens.refreshToken,
    userId: user?.id ?? claims.sub ?? '',
    email: user?.email ?? claims.email ?? '',
    fullName: user?.fullName ?? claims.name ?? claims.email ?? '',
    roles: user?.roles ? normalizeRoles(user.roles) : normalizeRoles(claims.roles),
  }
}

function restore(): Session | null {
  const stored = readSession()
  if (!stored) {
    return null
  }
  const claims = decodeClaims<Claims>(stored.accessToken)
  if (claims?.exp && claims.exp * 1000 < Date.now()) {
    writeSession(null)
    return null
  }
  return toSession({ ...stored } as TokenResponse)
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(() => restore())
  const [loading, setLoading] = useState(false)

  const login = useCallback(async (payload: LoginPayload) => {
    setLoading(true)
    try {
      const tokens = await authApi.login(payload)
      writeSession(tokens)
      const next = toSession(tokens)
      setSession(next)
      return next
    } finally {
      setLoading(false)
    }
  }, [])

  const register = useCallback(async (payload: RegisterPayload) => {
    setLoading(true)
    try {
      const tokens = await authApi.register(payload)
      writeSession(tokens)
      const next = toSession(tokens)
      setSession(next)
      return next
    } finally {
      setLoading(false)
    }
  }, [])

  const logout = useCallback(() => {
    writeSession(null)
    setSession(null)
  }, [])

  const refreshSession = useCallback(async () => {
    const stored = readSession()
    if (!stored?.refreshToken) {
      return
    }
    try {
      const tokens = await authApi.refresh(stored.refreshToken)
      writeSession(tokens)
      setSession(toSession(tokens))
    } catch {
      // Le refresh est lui aussi perime : la session locale doit disparaitre,
      // sinon l'interface continue d'afficher un compte que l'API refuse.
      writeSession(null)
      setSession(null)
    }
  }, [])

  const hasRole = useCallback(
    (...roles: Role[]) => !!session && roles.some((role) => session.roles.includes(role)),
    [session],
  )

  const value = useMemo<AuthState>(
    () => ({ session, loading, login, register, logout, refreshSession, hasRole }),
    [session, loading, login, register, logout, refreshSession, hasRole],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth doit être utilisé dans un AuthProvider')
  }
  return context
}
