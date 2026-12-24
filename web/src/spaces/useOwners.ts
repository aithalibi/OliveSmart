import { useQuery } from '@tanstack/react-query'
import { authApi } from '../api/endpoints'
import type { UserView } from '../api/types'

/**
 * Charge les comptes proprietaires des exploitations.
 *
 * L'API d'administration n'expose que `GET /auth/users/{id}` : on interroge les
 * identifiants distincts et on indexe le resultat pour l'affichage.
 */
export function useOwners(ownerIds: string[]) {
  const ids = [...new Set(ownerIds)].sort()
  const query = useQuery({
    queryKey: ['owners', ids],
    queryFn: async () => {
      const users = await Promise.all(ids.map((id) => authApi.user(id).catch(() => null)))
      return users.reduce<Record<string, UserView>>((acc, user) => {
        if (user) acc[user.id] = user
        return acc
      }, {})
    },
    enabled: ids.length > 0,
    staleTime: 5 * 60_000,
  })

  return {
    ...query,
    label: (ownerId: string) => {
      const owner = query.data?.[ownerId]
      return owner ? `${owner.fullName} · ${owner.email}` : null
    },
  }
}
