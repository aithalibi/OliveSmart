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

export type Tone = 'neutral' | 'positive' | 'warning' | 'danger' | 'info'

const TONE: Record<Tone, { ring: string; text: string; bg: string }> = {
  neutral: { ring: 'border-slate-200', text: 'text-slate-900', bg: 'bg-white' },
  positive: { ring: 'border-emerald-200', text: 'text-emerald-700', bg: 'bg-emerald-50/60' },
  warning: { ring: 'border-amber-200', text: 'text-amber-700', bg: 'bg-amber-50/60' },
  danger: { ring: 'border-rose-200', text: 'text-rose-700', bg: 'bg-rose-50/60' },
  info: { ring: 'border-sky-200', text: 'text-sky-700', bg: 'bg-sky-50/60' },
}

export function Stat({
  label,
  value,
  unit,
  hint,
  tone = 'neutral',
  icon,
  trend,
}: {
  label: string
  value: number | string
  unit?: string
  hint?: string
  tone?: Tone
  icon?: ReactNode
  trend?: ReactNode
}) {
  const palette = TONE[tone]
  return (
    <div className={`rounded-xl border ${palette.ring} ${palette.bg} p-4 shadow-sm`}>
      <div className="flex items-start justify-between gap-2">
        <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</p>
        {icon && <span className="text-lg leading-none opacity-70">{icon}</span>}
      </div>
      <p className={`mt-1 text-2xl font-semibold ${palette.text}`}>
        {value}
        {unit && <span className="ml-1 text-sm font-normal text-slate-500">{unit}</span>}
      </p>
      {hint && <p className="mt-1 text-xs text-slate-500">{hint}</p>}
      {trend && <div className="mt-2">{trend}</div>}
    </div>
  )
}

/** Bandeau d'information contextuel. */
export function Notice({ tone = 'info', title, children }: { tone?: Tone; title?: string; children: ReactNode }) {
  const palette: Record<Tone, string> = {
    neutral: 'bg-slate-50 text-slate-700',
    positive: 'bg-emerald-50 text-emerald-800',
    warning: 'bg-amber-50 text-amber-800',
    danger: 'bg-rose-50 text-rose-800',
    info: 'bg-sky-50 text-sky-800',
  }
  return (
    <div className={`rounded-lg px-4 py-3 text-sm ${palette[tone]}`}>
      {title && <p className="font-medium">{title}</p>}
      <div className={title ? 'mt-0.5' : undefined}>{children}</div>
    </div>
  )
}

/** Paire libellé / valeur compacte pour les panneaux de détail. */
export function Field({ label, value, mono }: { label: string; value: ReactNode; mono?: boolean }) {
  return (
    <div>
      <dt className="text-[11px] font-medium uppercase tracking-wide text-slate-400">{label}</dt>
      <dd className={`mt-0.5 text-sm text-slate-800 ${mono ? 'font-mono text-xs' : ''}`}>{value ?? '—'}</dd>
    </div>
  )
}

export function ProgressBar({ value, max, tone = 'neutral' }: { value: number; max: number; tone?: Tone }) {
  const ratio = max <= 0 ? 0 : Math.min(1, Math.max(0, value / max))
  const bar: Record<Tone, string> = {
    neutral: 'bg-slate-500',
    positive: 'bg-emerald-500',
    warning: 'bg-amber-500',
    danger: 'bg-rose-500',
    info: 'bg-sky-500',
  }
  return (
    <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
      <div className={`h-full rounded-full ${bar[tone]}`} style={{ width: `${ratio * 100}%` }} />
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
    ENVOYE: 'bg-emerald-100 text-emerald-700',
    EN_ATTENTE: 'bg-amber-100 text-amber-700',
    ECHEC: 'bg-rose-100 text-rose-700',
    ABANDONNE: 'bg-slate-100 text-slate-600',
    CRITIQUE: 'bg-rose-100 text-rose-700',
    AVERTISSEMENT: 'bg-amber-100 text-amber-700',
    INFO: 'bg-sky-100 text-sky-700',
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
