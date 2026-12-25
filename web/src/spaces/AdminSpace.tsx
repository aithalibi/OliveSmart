import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { authApi, farmApi } from '../api/endpoints'
import { ROLE_LABELS, ROLES, type Role } from '../api/types'
import { useAuth } from '../auth/AuthProvider'
import { currentUserId } from '../auth/currentUser'
import { Card, EmptyState, ErrorState, Notice, Spinner } from '../components/ui'
import { useOwners } from './useOwners'

export function AdminSpace() {
  const queryClient = useQueryClient()
  const { session, hasRole, refreshSession } = useAuth()
  const isAdmin = hasRole('ADMIN')
  const userId = session?.userId ?? currentUserId()
  const [farmName, setFarmName] = useState('')
  const [region, setRegion] = useState('Meknès')
  const [error, setError] = useState<string | null>(null)

  const farms = useQuery({ queryKey: ['farms'], queryFn: farmApi.list })
  const me = useQuery({
    queryKey: ['auth-user', userId],
    queryFn: () => authApi.user(userId as string),
    enabled: !!userId,
  })
  const createFarm = useMutation({
    mutationFn: () => farmApi.create({ name: farmName, region, ownerId: isAdmin ? userId : null }),
    onSuccess: () => {
      setFarmName('')
      setError(null)
      void queryClient.invalidateQueries({ queryKey: ['farms'] })
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Création impossible'),
  })

  const changeRoles = useMutation({
    mutationFn: (roles: Role[]) => authApi.changeRoles(userId as string, roles),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['auth-user', userId] })
      // Le jeton porte les roles : il faut en emettre un nouveau pour que
      // les menus et gardes de route suivent immediatement.
      await refreshSession()
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Mise à jour impossible'),
  })

  const myRoles = me.data?.roles ?? []
  const owners = useOwners((farms.data ?? []).map((farm) => farm.ownerId))

  function toggleRole(role: Role) {
    if (!userId || changeRoles.isPending) return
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
          Exploitations et rôles du compte.
        </p>
      </div>

      {error && <Notice tone="danger">{error}</Notice>}

      <Card title="Créer une exploitation">
        {!isAdmin && (
          <p className="mb-3 text-sm text-slate-500">
            Votre exploitation principale. Vous pouvez en créer plusieurs si vous gérez
            plusieurs domaines.
          </p>
        )}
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
                  <td className="py-2 text-slate-600">
                    {owners.label(farm.ownerId) ?? (
                      <span className="font-mono text-xs text-slate-400">{farm.ownerId.slice(0, 8)}…</span>
                    )}
                  </td>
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
                  {ROLE_LABELS[role]}
                </label>
              ))}
            </div>
          </>
        )}
      </Card>

    </>
  )
}
