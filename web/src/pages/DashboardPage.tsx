import { useQuery } from '@tanstack/react-query'
import { analyticsApi, farmApi, irrigationApi } from '../api/endpoints'
import { Card, EmptyState, ErrorState, Spinner, Stat } from '../components/ui'
import { useAuth } from '../auth/AuthProvider'

export function DashboardPage() {
  const { hasRole, session } = useAuth()
  const farms = useQuery({ queryKey: ['farms'], queryFn: farmApi.list })
  const recos = useQuery({ queryKey: ['recommendations'], queryFn: () => irrigationApi.list() })
  const alerts = useQuery({
    queryKey: ['alerts', 'open'],
    queryFn: () => analyticsApi.alerts(true),
    enabled: hasRole('AGRONOME', 'ML_ENGINEER', 'ADMIN'),
  })

  const pending = recos.data?.filter((r) => r.status === 'EN_ATTENTE_VALIDATION') ?? []
  const blocked = recos.data?.filter((r) => r.status === 'BLOQUEE') ?? []

  return (
    <>
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Bonjour {session?.fullName || 'à vous'}</h1>
        <p className="text-sm text-slate-500">Vue consolidée de vos parcelles et des recommandations en cours.</p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat label="Exploitations" value={farms.data?.length ?? 0} />
        <Stat label="Recommandations" value={recos.data?.length ?? 0} />
        <Stat label="En attente de validation" value={pending.length} hint="Action agronome requise" />
        <Stat label="Bloquées" value={blocked.length} hint="Sonde muette ou données manquantes" />
      </div>

      <Card title="Recommandations à traiter">
        {recos.isLoading && <Spinner />}
        {recos.error && <ErrorState error={recos.error} />}
        {recos.data && pending.length === 0 && <EmptyState message="Aucune recommandation en attente." />}
        {pending.length > 0 && (
          <ul className="divide-y divide-slate-100">
            {pending.slice(0, 5).map((r) => (
              <li key={r.id} className="flex items-center justify-between py-3 text-sm">
                <span className="text-slate-700">
                  Parcelle {r.parcelId.slice(0, 8)} · {r.doseMm} mm
                </span>
                <span className="text-slate-500">horizon {r.horizonDays} j</span>
              </li>
            ))}
          </ul>
        )}
      </Card>

      {hasRole('AGRONOME', 'ML_ENGINEER', 'ADMIN') && (
        <Card title="Alertes de qualité ouvertes">
          {alerts.isLoading && <Spinner />}
          {alerts.error && <ErrorState error={alerts.error} />}
          {alerts.data && alerts.data.length === 0 && <EmptyState message="Aucune alerte ouverte." />}
          {alerts.data && alerts.data.length > 0 && (
            <ul className="divide-y divide-slate-100">
              {alerts.data.map((a) => (
                <li key={a.id} className="py-3 text-sm">
                  <p className="font-medium text-slate-800">{a.modelCode}</p>
                  <p className="text-slate-500">{a.message}</p>
                </li>
              ))}
            </ul>
          )}
        </Card>
      )}
    </>
  )
}
