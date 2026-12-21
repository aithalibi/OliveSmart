import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { notificationApi } from '../api/endpoints'
import { Card, EmptyState, ErrorState, Spinner } from '../components/ui'

const TYPES = ['recommendationAwaitingValidation', 'probeStale', 'qualityDegraded', 'irrigationApplied']
const CANAUX = ['EMAIL', 'SMS', 'WHATSAPP'] as const

export function AccountPage() {
  const queryClient = useQueryClient()
  const [type, setType] = useState(TYPES[0])
  const [canal, setCanal] = useState<(typeof CANAUX)[number]>('EMAIL')
  const [adresse, setAdresse] = useState('')
  const [error, setError] = useState<string | null>(null)

  const subscriptions = useQuery({
    queryKey: ['subscriptions'],
    queryFn: notificationApi.subscriptions,
  })

  const create = useMutation({
    mutationFn: notificationApi.subscribe,
    onSuccess: () => {
      setAdresse('')
      void queryClient.invalidateQueries({ queryKey: ['subscriptions'] })
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Abonnement refusé'),
  })

  const remove = useMutation({
    mutationFn: notificationApi.unsubscribe,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['subscriptions'] }),
  })

  function onSubmit(event: FormEvent) {
    event.preventDefault()
    setError(null)
    create.mutate({ type, canal, adresse })
  }

  return (
    <>
      <Card title="Mes notifications">
        {subscriptions.isLoading && <Spinner />}
        {subscriptions.error && <ErrorState error={subscriptions.error} />}
        {subscriptions.data && subscriptions.data.length === 0 && (
          <EmptyState message="Aucun abonnement : vous ne recevrez aucune alerte." />
        )}
        {subscriptions.data && subscriptions.data.length > 0 && (
          <ul className="divide-y divide-slate-100">
            {subscriptions.data.map((s) => (
              <li key={s.id} className="flex items-center justify-between gap-3 py-3 text-sm">
                <div>
                  <p className="font-medium text-slate-800">{s.type}</p>
                  <p className="text-slate-500">
                    {s.canal} · {s.adresse}
                  </p>
                </div>
                <button
                  type="button"
                  className="btn-ghost"
                  disabled={!s.actif || remove.isPending}
                  onClick={() => remove.mutate(s.id)}
                >
                  {s.actif ? 'Désactiver' : 'Inactif'}
                </button>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <Card title="Ajouter un abonnement">
        <form onSubmit={onSubmit} className="grid gap-4 sm:grid-cols-3">
          <div>
            <label className="label" htmlFor="type">
              Type d&apos;alerte
            </label>
            <select id="type" className="input" value={type} onChange={(e) => setType(e.target.value)}>
              {TYPES.map((t) => (
                <option key={t} value={t}>
                  {t}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="canal">
              Canal
            </label>
            <select
              id="canal"
              className="input"
              value={canal}
              onChange={(e) => setCanal(e.target.value as (typeof CANAUX)[number])}
            >
              {CANAUX.map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="adresse">
              Adresse
            </label>
            <input
              id="adresse"
              className="input"
              value={adresse}
              onChange={(e) => setAdresse(e.target.value)}
              required
            />
          </div>
          {error && <p className="sm:col-span-3 rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{error}</p>}
          <div className="sm:col-span-3">
            <button type="submit" className="btn-primary" disabled={create.isPending}>
              S&apos;abonner
            </button>
          </div>
        </form>
      </Card>
    </>
  )
}
