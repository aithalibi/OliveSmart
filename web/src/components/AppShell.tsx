import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthProvider'
import type { Role } from '../api/types'

interface NavItem {
  to: string
  label: string
  roles: Role[]
}

const NAV: NavItem[] = [
  { to: '/', label: 'Tableau de bord', roles: ['EXPLOITANT', 'AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN'] },
  { to: '/exploitant', label: 'Espace exploitant', roles: ['EXPLOITANT', 'ADMIN'] },
  { to: '/agronome', label: 'Espace agronome', roles: ['AGRONOME', 'ADMIN'] },
  { to: '/planificateur', label: 'Espace planificateur', roles: ['PLANIFICATEUR', 'ADMIN'] },
  { to: '/admin', label: 'Administration', roles: ['ADMIN'] },
  { to: '/ml', label: 'Modèles & qualité', roles: ['ML_ENGINEER', 'ADMIN'] },
  { to: '/compte', label: 'Mon compte', roles: ['EXPLOITANT', 'AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN'] },
]

export function AppShell() {
  const { session, logout, hasRole } = useAuth()
  const navigate = useNavigate()

  const visible = NAV.filter((item) => hasRole(...item.roles))

  return (
    <div className="min-h-screen lg:flex">
      <aside className="border-b border-slate-200 bg-white lg:min-h-screen lg:w-64 lg:border-b-0 lg:border-r">
        <div className="flex items-center gap-2 px-5 py-4">
          <img src="/olive.svg" alt="" className="h-8 w-8" />
          <div>
            <p className="text-sm font-semibold text-slate-900">OliveSmart</p>
            <p className="text-xs text-slate-500">Irrigation oléicole</p>
          </div>
        </div>
        <nav className="flex gap-1 overflow-x-auto px-3 pb-3 lg:flex-col lg:overflow-visible">
          {visible.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/'}
              className={({ isActive }) =>
                `whitespace-nowrap rounded-lg px-3 py-2 text-sm transition ${
                  isActive ? 'bg-olive-50 font-medium text-olive-700' : 'text-slate-600 hover:bg-slate-100'
                }`
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      </aside>

      <div className="flex-1">
        <header className="flex items-center justify-between gap-4 border-b border-slate-200 bg-white px-5 py-3">
          <div>
            <p className="text-sm font-medium text-slate-800">{session?.fullName || session?.email}</p>
            <p className="text-xs text-slate-500">{session?.roles.join(' · ')}</p>
          </div>
          <button
            type="button"
            className="btn-ghost"
            onClick={() => {
              logout()
              navigate('/login', { replace: true })
            }}
          >
            Déconnexion
          </button>
        </header>
        <main className="mx-auto max-w-6xl space-y-6 p-5">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
