import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { irrigationApi } from '../api/endpoints'
import type { DecisionHumaine, Recommendation } from '../api/types'
import { Card, EmptyState, ErrorState, Spinner, StatusBadge } from '../components/ui'

function TraceDetails({ id }: { id: string }) {
  const trace = useQuery({
    queryKey: ['recommendation-trace', id],
    queryFn: () => irrigationApi.trace(id),
  })
  if (trace.isLoading) return <Spinner label="Chargement de la traçabilité…" />
  if (trace.error) return <ErrorState error={trace.error} />
  if (!trace.data) return null
  return (
    <div className="grid gap-3 rounded-lg bg-slate-50 p-3 text-xs sm:grid-cols-2">
      <div>
        <p className="font-medium text-slate-700">Entrées</p>
        <ul className="mt-1 space-y-0.5 text-slate-600">
          {trace.data.inputs.map((line) => (
            <li key={line}>{line}</li>
          ))}
        </ul>
      </div>
      <div>
        <p className="font-medium text-slate-700">Règles de sécurité</p>
        <ul className="mt-1 space-y-0.5 text-slate-600">
          {trace.data.security.map((rule) => (
            <li key={rule.rule}>
              <StatusBadge status={rule.outcome} /> {rule.rule}
              {rule.detail ? ` — ${rule.detail}` : ''}
            </li>
          ))}
        </ul>
      </div>
    </div>
  )
}

export function AgronomeSpace() {
  const queryClient = useQueryClient()
  const [comment, setComment] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [expanded, setExpanded] = useState<string | null>(null)

  const recos = useQuery({ queryKey: ['recommendations'], queryFn: () => irrigationApi.list() })
  const pending =
    recos.data?.filter((r) => r.status === 'EN_ATTENTE_VALIDATION' || r.status === 'BLOQUEE') ?? []

  const decide = useMutation({
    mutationFn: (input: { recommendation: Recommendation; decision: DecisionHumaine; doseMm?: number }) =>
      irrigationApi.decide(
        input.recommendation.id,
        input.decision,
        input.doseMm,
        comment || undefined,
      ),
    onSuccess: () => {
      setComment('')
      setError(null)
      void queryClient.invalidateQueries({ queryKey: ['recommendations'] })
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Décision refusée'),
  })

  return (
    <>
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Espace agronome</h1>
        <p className="text-sm text-slate-500">
          Examinez la traçabilité de chaque recommandation, puis validez, ajustez ou rejetez la dose proposée.
        </p>
      </div>

      <Card title={`File de validation (${pending.length})`}>
        {recos.isLoading && <Spinner />}
        {recos.error && <ErrorState error={recos.error} />}
        {recos.data && pending.length === 0 && <EmptyState message="Aucune recommandation en attente." />}
        {pending.length > 0 && (
          <>
            <ul className="divide-y divide-slate-100">
              {pending.map((r) => (
                <li key={r.id} className="space-y-2 py-4 text-sm">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <p className="font-medium text-slate-800">
                        Parcelle {r.parcelId.slice(0, 8)} · {r.doseMm} mm
                      </p>
                      <p className="text-slate-500">
                        intervalle {r.intervalLowMm}–{r.intervalHighMm} mm · {r.modelCode ?? 'nominal'}{' '}
                        {r.modelVersion ?? ''} · horizon {r.horizonDays} j
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      <StatusBadge status={r.status} />
                      <button
                        type="button"
                        className="btn-ghost"
                        onClick={() => setExpanded(expanded === r.id ? null : r.id)}
                      >
                        {expanded === r.id ? 'Masquer' : 'Traçabilité'}
                      </button>
                    </div>
                  </div>

                  {expanded === r.id && <TraceDetails id={r.id} />}

                  {r.blockReason && (
                    <p className="rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">{r.blockReason}</p>
                  )}

                  <div className="flex flex-wrap items-end gap-2">
                    <div className="min-w-[220px] flex-1">
                      <label className="label" htmlFor={`comment-${r.id}`}>
                        Commentaire
                      </label>
                      <input
                        id={`comment-${r.id}`}
                        className="input"
                        value={comment}
                        onChange={(e) => setComment(e.target.value)}
                        placeholder="Observation de terrain…"
                      />
                    </div>
                    <button
                      type="button"
                      className="btn-primary"
                      disabled={decide.isPending}
                      onClick={() => decide.mutate({ recommendation: r, decision: 'VALIDEE' })}
                    >
                      Valider
                    </button>
                    <button
                      type="button"
                      className="btn-ghost"
                      disabled={decide.isPending}
                      onClick={() =>
                        decide.mutate({ recommendation: r, decision: 'MODIFIEE', doseMm: Math.max(0, r.doseMm - 1) })
                      }
                    >
                      Ajuster (−1 mm)
                    </button>
                    <button
                      type="button"
                      className="btn-ghost"
                      disabled={decide.isPending}
                      onClick={() => decide.mutate({ recommendation: r, decision: 'REJETEE' })}
                    >
                      Rejeter
                    </button>
                  </div>
                </li>
              ))}
            </ul>
            {error && <p className="mt-3 rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{error}</p>}
          </>
        )}
      </Card>
    </>
  )
}
