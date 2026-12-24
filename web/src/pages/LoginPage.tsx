import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthProvider'

export function LoginPage() {
  const { login, register, loading, session } = useAuth()
  const navigate = useNavigate()
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (session) {
      navigate('/', { replace: true })
    }
  }, [session, navigate])

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    setError(null)
    try {
      if (mode === 'login') {
        await login({ email, password })
      } else {
        await register({ email, password, fullName })
      }
      navigate('/', { replace: true })
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Connexion impossible')
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center px-4">
      <div className="w-full max-w-md">
        <div className="mb-6 flex items-center gap-3">
          <img src="/olive.svg" alt="" className="h-10 w-10" />
          <div>
            <h1 className="text-lg font-semibold text-slate-900">OliveSmart Maroc</h1>
            <p className="text-sm text-slate-500">Recommandation d&apos;irrigation oléicole</p>
          </div>
        </div>

        <form onSubmit={onSubmit} className="card space-y-4">
          <div className="flex rounded-lg bg-slate-100 p-1 text-sm">
            <button
              type="button"
              className={`flex-1 rounded-md py-1.5 ${mode === 'login' ? 'bg-white font-medium shadow-sm' : 'text-slate-600'}`}
              onClick={() => setMode('login')}
            >
              Connexion
            </button>
            <button
              type="button"
              className={`flex-1 rounded-md py-1.5 ${mode === 'register' ? 'bg-white font-medium shadow-sm' : 'text-slate-600'}`}
              onClick={() => setMode('register')}
            >
              Créer un compte
            </button>
          </div>

          {mode === 'register' && (
            <div>
              <label className="label" htmlFor="fullName">
                Nom complet
              </label>
              <input
                id="fullName"
                className="input"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                required
              />
            </div>
          )}

          <div>
            <label className="label" htmlFor="email">
              Adresse e-mail
            </label>
            <input
              id="email"
              type="email"
              className="input"
              autoComplete="username"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
          </div>

          <div>
            <label className="label" htmlFor="password">
              Mot de passe
            </label>
            <input
              id="password"
              type="password"
              className="input"
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              minLength={mode === 'register' ? 10 : undefined}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
            {mode === 'register' && (
              <p className="mt-1 text-xs text-slate-500">10 caractères minimum.</p>
            )}
          </div>

          {mode === 'register' && (
            <p className="rounded-lg bg-sky-50 px-3 py-2 text-sm text-sky-800">
              Votre compte est créé avec le rôle <strong>Exploitant</strong>. Un administrateur peut
              vous attribuer d&apos;autres rôles ensuite.
            </p>
          )}

          {error && <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{error}</p>}

          <button type="submit" className="btn-primary w-full" disabled={loading}>
            {loading ? 'Patientez…' : mode === 'login' ? 'Se connecter' : "Créer le compte"}
          </button>
        </form>
      </div>
    </div>
  )
}
