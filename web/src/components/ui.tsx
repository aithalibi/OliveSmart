import type { ReactNode } from 'react'
import { ApiError } from '../api/client'

export function Card({ title, actions, children }: { title?: string; actions?: ReactNode; children: ReactNode }) {
  return (
    <section className="card">
      {(title || actions) && (
        <header className="mb-4 flex items-center justify-between gap-3">
          {title && <h2 className="text-base font-semibold text-slate-800">{title}</h2>}
          {actions}
        </header>
      )}
      {children}
    </section>
  )
}

export function Stat({ label, value, unit, hint }: { label: string; value: number | string; unit?: string; hint?: string }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</p>
      <p className="mt-1 text-2xl font-semibold text-slate-900">
        {value}
        {unit && <span className="ml-1 text-sm font-normal text-slate-500">{unit}</span>}
      </p>
      {hint && <p className="mt-1 text-xs text-slate-500">{hint}</p>}
    </div>
  )
}

export function StatusBadge({ status }: { status: string }) {
  const palette: Record<string, string> = {
    VALIDEE: 'bg-emerald-100 text-emerald-700',
    MODIFIEE: 'bg-sky-100 text-sky-700',
    APPLIQUEE: 'bg-olive-100 text-olive-700',
    GENEREE: 'bg-slate-100 text-slate-600',
    EN_ATTENTE_VALIDATION: 'bg-amber-100 text-amber-700',
    EXPIREE: 'bg-slate-100 text-slate-500',
    REJETEE: 'bg-rose-100 text-rose-700',
    BLOQUEE: 'bg-rose-100 text-rose-700',
    ACTIVE: 'bg-emerald-100 text-emerald-700',
    FALLOW: 'bg-amber-100 text-amber-700',
    ARCHIVED: 'bg-slate-100 text-slate-600',
    PROMUE: 'bg-emerald-100 text-emerald-700',
    CANDIDATE: 'bg-amber-100 text-amber-700',
    ARCHIVEE: 'bg-slate-100 text-slate-600',
    PASSEE: 'bg-emerald-100 text-emerald-700',
    AJUSTEE: 'bg-amber-100 text-amber-700',
    BLOQUANTE: 'bg-rose-100 text-rose-700',
  }
  return <span className={`badge ${palette[status] ?? 'bg-slate-100 text-slate-600'}`}>{status}</span>
}

export function EmptyState({ message }: { message: string }) {
  return <p className="py-8 text-center text-sm text-slate-500">{message}</p>
}

export function ErrorState({ error }: { error: unknown }) {
  const message =
    error instanceof ApiError && error.status === 403
      ? "Vous n'avez pas les droits nécessaires pour cette action."
      : error instanceof Error
        ? error.message
        : 'Erreur inattendue'
  return <p className="rounded-lg bg-rose-50 px-4 py-3 text-sm text-rose-700">{message}</p>
}

export function Forbidden() {
  return (
    <div className="mx-auto max-w-lg py-16 text-center">
      <p className="text-4xl font-semibold text-slate-300">403</p>
      <h2 className="mt-3 text-lg font-semibold text-slate-800">Accès non autorisé</h2>
      <p className="mt-2 text-sm text-slate-500">
        Votre compte ne dispose pas des droits nécessaires pour consulter cet espace.
      </p>
    </div>
  )
}

export function Spinner({ label = 'Chargement…' }: { label?: string }) {
  return (
    <div className="flex items-center gap-2 py-6 text-sm text-slate-500">
      <span className="h-4 w-4 animate-spin rounded-full border-2 border-olive-500 border-t-transparent" />
      {label}
    </div>
  )
}
