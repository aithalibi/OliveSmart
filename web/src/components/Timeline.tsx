import type { ReactNode } from 'react'

export type StepState = 'done' | 'active' | 'blocked' | 'pending'

export interface TimelineStep {
  title: string
  detail?: string | null
  state: StepState
  badge?: ReactNode
  meta?: string
}

const DOT: Record<StepState, string> = {
  done: 'bg-emerald-500 ring-emerald-100',
  active: 'bg-amber-500 ring-amber-100',
  blocked: 'bg-rose-500 ring-rose-100',
  pending: 'bg-slate-300 ring-slate-100',
}

/** Chaîne de décision verticale : chaque étape garde sa trace et son verdict. */
export function Timeline({ steps }: { steps: TimelineStep[] }) {
  if (steps.length === 0) return <p className="text-sm text-slate-500">Aucune étape enregistrée.</p>
  return (
    <ol className="space-y-0">
      {steps.map((step, index) => (
        <li key={`${step.title}-${index}`} className="relative flex gap-3 pb-4 last:pb-0">
          {index < steps.length - 1 && (
            <span className="absolute left-[5px] top-4 h-full w-px bg-slate-200" aria-hidden="true" />
          )}
          <span
            className={`relative z-10 mt-1.5 h-[11px] w-[11px] shrink-0 rounded-full ring-4 ${DOT[step.state]}`}
            aria-hidden="true"
          />
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-2">
              <p className="text-sm font-medium text-slate-800">{step.title}</p>
              {step.badge}
            </div>
            {step.detail && <p className="mt-0.5 text-xs leading-relaxed text-slate-500">{step.detail}</p>}
            {step.meta && <p className="mt-0.5 text-[11px] uppercase tracking-wide text-slate-400">{step.meta}</p>}
          </div>
        </li>
      ))}
    </ol>
  )
}
