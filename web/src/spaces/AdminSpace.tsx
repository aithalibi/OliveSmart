import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { authApi, farmApi, notificationApi } from '../api/endpoints'
import { CANAUX, ROLES, type Canal, type Role } from '../api/types'
import { useAuth } from '../auth/AuthProvider'
import { currentUserId } from '../auth/currentUser'
import { Card, EmptyState, ErrorState, Spinner, StatusBadge } from '../components/ui'

export function AdminSpace() {
  const queryClient = useQueryClient()
  const { session, hasRole } = useAuth()
  const isAdmin = hasRole('ADMIN')
  const userId = session?.userId ?? currentUserId()
  const [farmName, setFarmName] = useState('')
  const [region, setRegion] = useState('Meknès')
  const [error, setError] = useState<string | null>(null)
  const [subscriptionType, setSubscriptionType] = useState('IRRIGATION_DUE')
  const [canal, setCanal] = useState<Canal>('EMAIL')
  const [adresse, setAdresse] = useState('')

  const farms = useQuery({ queryKey: ['farms'], queryFn: farmApi.list })
  const me = useQuery({
    queryKey: ['auth-user', userId],
    queryFn: () => authApi.user(userId!),
    enabled: !!userId && isAdmin,
  })
  const subscriptions = useQuery({
    queryKey: ['subscriptions'],
    queryFn: notificationApi.subscriptions,
  })
  const notifications = useQuery({
    queryKey: ['notifications'],
    queryFn: () => notificationApi.alerts(false),
  })

  const createFarm = useMutation({
    mutationFn: () => farmApi.create({ name: farmName, region, ownerId: userId }),
    onSuccess: () => {
      setFarmName('')
      setError(null)
      void queryClient.invalidateQueries({ queryKey: ['farms'] })
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Création impossible'),
  })

  const changeRoles = useMutation({
    mutationFn: (roles: Role[]) => authApi.changeRoles(userId!, roles),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['auth-user', userId] }),
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Mise à jour impossible'),
  })

  const subscribe = useMutation({
    mutationFn: () => notificationApi.subscribe({ type: subscriptionType, canal, adresse }),
    onSuccess: () => {
      setAdresse('')
      void queryClient.invalidateQueries({ queryKey: ['subscriptions'] })
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Abonnement refusé'),
  })

  const unsubscribe = useMutation({
    mutationFn: notificationApi.unsubscribe,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['subscriptions'] }),
  })

  const myRoles = me.data?.roles ?? []

  function toggleRole(role: Role) {
    if (!userId) return
    const next = myRoles.includes(role) ? myRoles.filter((r) => r !== role) : [...myRoles, role]
    if (next.length > 0) {
      changeRoles.mutate(next)
    }
  }

  return (
    <>
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Administration</h1>
        <p className="text-sm text-slate-500">
          Exploitations, rôles du compte et abonnements aux notifications.
        </p>
      </div>

      <Card title="Créer une exploitation">
        <form
          className="grid gap-4 sm:grid-cols-3"
          onSubmit={(e) => {
            e.preventDefault()
            setError(null)
            createFarm.mutate()
          }}
        >
          <div className="sm:col-span-2">
            <label className="label" htmlFor="farm-name">
              Nom
            </label>
            <input
              id="farm-name"
              className="input"
              value={farmName}
              onChange={(e) => setFarmName(e.target.value)}
              required
            />
          </div>
          <div>
            <label className="label" htmlFor="farm-region">
              Région
            </label>
            <input id="farm-region" className="input" value={region} onChange={(e) => setRegion(e.target.value)} />
          </div>
          <div className="sm:col-span-3">
            <button type="submit" className="btn-primary" disabled={!userId || createFarm.isPending}>
              Créer
            </button>
          </div>
        </form>
      </Card>

      <Card title="Exploitations">
        {farms.isLoading && <Spinner />}
        {farms.error && <ErrorState error={farms.error} />}
        {farms.data && farms.data.length === 0 && <EmptyState message="Aucune exploitation." />}
        {farms.data && farms.data.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <th className="py-2">Nom</th>
                <th className="py-2">Région</th>
                <th className="py-2">Propriétaire</th>
                <th className="py-2">Créée le</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {farms.data.map((farm) => (
                <tr key={farm.id}>
                  <td className="py-2 font-medium text-slate-800">{farm.name}</td>
                  <td className="py-2 text-slate-600">{farm.region ?? '—'}</td>
                  <td className="py-2 font-mono text-xs text-slate-500">{farm.ownerId.slice(0, 8)}</td>
                  <td className="py-2 text-slate-600">
                    {new Date(farm.createdAt).toLocaleDateString('fr-FR')}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>

      <Card title="Rôles du compte">
        {!isAdmin && (
          <p className="text-sm text-slate-500">
            La gestion des rôles est réservée aux administrateurs.
          </p>
        )}
        {isAdmin && me.isLoading && <Spinner />}
        {isAdmin && me.error && <ErrorState error={me.error} />}
        {isAdmin && me.data && (
          <>
            <p className="mb-3 text-sm text-slate-600">
              {me.data.fullName} · {me.data.email}
            </p>
            <div className="flex flex-wrap gap-2">
              {ROLES.filter((role) => role !== 'SERVICE').map((role) => (
                <label
                  key={role}
                  className={`cursor-pointer rounded-full border px-3 py-1 text-sm ${
                    myRoles.includes(role)
                      ? 'border-emerald-600 bg-emerald-50 text-emerald-800'
                      : 'border-slate-300 text-slate-600'
                  }`}
                >
                  <input
                    type="checkbox"
                    className="sr-only"
                    checked={myRoles.includes(role)}
                    disabled={changeRoles.isPending}
                    onChange={() => toggleRole(role)}
                  />
                  {role}
                </label>
              ))}
            </div>
          </>
        )}
      </Card>

      <Card title="Abonnements aux notifications">
        {subscriptions.isLoading && <Spinner />}
        {subscriptions.error && <ErrorState error={subscriptions.error} />}
        {subscriptions.data && subscriptions.data.length === 0 && (
          <EmptyState message="Aucun abonnement." />
        )}
        {subscriptions.data && subscriptions.data.length > 0 && (
          <ul className="divide-y divide-slate-100">
            {subscriptions.data.map((subscription) => (
              <li key={subscription.id} className="flex items-center justify-between gap-3 py-3 text-sm">
                <div>
                  <p className="font-medium text-slate-800">
                    {subscription.type} · {subscription.canal}
                  </p>
                  <p className="text-slate-500">{subscription.adresse}</p>
                </div>
                <div className="flex items-center gap-2">
                  <StatusBadge status={subscription.actif ? 'ACTIVE' : 'ARCHIVED'} />
                  <button
                    type="button"
                    className="btn-ghost"
                    disabled={unsubscribe.isPending}
                    onClick={() => unsubscribe.mutate(subscription.id)}
                  >
                    Désactiver
                  </button>
                </div>
              </li>
            ))}
          </ul>
        )}

        <form
          className="mt-4 grid items-end gap-3 border-t border-slate-100 pt-4 sm:grid-cols-4"
          onSubmit={(e) => {
            e.preventDefault()
            setError(null)
            subscribe.mutate()
          }}
        >
          <div>
            <label className="label" htmlFor="sub-type">
              Type d&apos;alerte
            </label>
            <input
              id="sub-type"
              className="input"
              value={subscriptionType}
              onChange={(e) => setSubscriptionType(e.target.value)}
              required
            />
          </div>
          <div>
            <label className="label" htmlFor="sub-canal">
              Canal
            </label>
            <select
              id="sub-canal"
              className="input"
              value={canal}
              onChange={(e) => setCanal(e.target.value as Canal)}
            >
              {CANAUX.map((option) => (
                <option key={option} value={option}>
                  {option}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="sub-adresse">
              Adresse
            </label>
            <input
              id="sub-adresse"
              className="input"
              value={adresse}
              onChange={(e) => setAdresse(e.target.value)}
              required
            />
          </div>
          <button type="submit" className="btn-primary" disabled={subscribe.isPending}>
            S&apos;abonner
          </button>
        </form>
        {error && <p className="mt-3 rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{error}</p>}
      </Card>

      <Card title="Notifications récentes">
        {notifications.isLoading && <Spinner />}
        {notifications.error && <ErrorState error={notifications.error} />}
        {notifications.data && notifications.data.length === 0 && (
          <EmptyState message="Aucune notification." />
        )}
        {notifications.data && notifications.data.length > 0 && (
          <ul className="divide-y divide-slate-100">
            {notifications.data.map((alert) => (
              <li key={alert.id} className="py-3 text-sm">
                <p className="font-medium text-slate-800">
                  {alert.title}{' '}
                  <span className="text-xs text-slate-500">
                    ({alert.sentCount} envoyées, {alert.failedCount} échecs)
                  </span>
                </p>
                <p className="text-slate-500">{alert.message}</p>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </>
  )
}
