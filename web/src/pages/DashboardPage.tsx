import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { analyticsApi, alertApi, farmApi, irrigationApi, predictionApi } from '../api/endpoints'
import type { ParcelSchedule } from '../api/types'
import { useAuth } from '../auth/AuthProvider'
import { BarChart } from '../components/charts'
import { DataTable, type Column } from '../components/DataTable'
import { Card, EmptyState, ErrorState, Field, Notice, Spinner, Stat, StatusBadge } from '../components/ui'

const SPACES = [
  { to: '/exploitant', label: 'Espace exploitant', roles: ['EXPLOITANT', 'ADMIN'], description: 'Parcelles, bilan hydrique, irrigations réalisées.' },
  { to: '/agronome', label: 'Espace agronome', roles: ['AGRONOME', 'ADMIN'], description: 'Validation des doses et traçabilité des décisions.' },
  { to: '/planificateur', label: 'Espace planificateur', roles: ['PLANIFICATEUR', 'ADMIN'], description: 'Planning des tours d’eau et volumes de campagne.' },
  { to: '/ml', label: 'Modèles & qualité', roles: ['ML_ENGINEER', 'ADMIN'], description: 'Worker d’inférence, métriques, promotion des versions.' },
  { to: '/admin', label: 'Administration', roles: ['ADMIN'], description: 'Utilisateurs, rôles et exploitation.' },
] as const

export function DashboardPage() {
  const { hasRole, session } = useAuth()
  const isAgro = hasRole('AGRONOME', 'PLANIFICATEUR', 'ADMIN')
  const isMl = hasRole('ML_ENGINEER', 'ADMIN')

  const farms = useQuery({ queryKey: ['farms'], queryFn: farmApi.list })
  const parcels = useQuery({
    queryKey: ['all-parcels'],
    queryFn: async () => {
      const lists = await Promise.all((farms.data ?? []).map((farm) => farmApi.parcels(farm.id)))
      return lists.flat()
    },
    enabled: !!farms.data && farms.data.length > 0,
  })
  const recos = useQuery({ queryKey: ['recommendations'], queryFn: () => irrigationApi.list() })
  const schedule = useQuery({
    queryKey: ['schedule-all', 7],
    queryFn: () => irrigationApi.schedule((parcels.data ?? []).map((p) => p.id), 7),
    enabled: !!parcels.data && parcels.data.length > 0 && isAgro,
  })
  const alerts = useQuery({
    queryKey: ['quality-alerts-open'],
    queryFn: () => analyticsApi.alerts(true),
    enabled: isMl,
  })
  const businessAlerts = useQuery({
    queryKey: ['alerts-all'],
    queryFn: () => alertApi.list(),
  })
  const inference = useQuery({
    queryKey: ['models', 'inference'],
    queryFn: predictionApi.inferenceStatus,
    refetchInterval: 120_000,
  })
  const quality = useQuery({ queryKey: ['quality'], queryFn: () => analyticsApi.quality(), enabled: isMl })

  const pending = (recos.data ?? []).filter((r) => r.status === 'EN_ATTENTE_VALIDATION')
  const blocked = (recos.data ?? []).filter((r) => r.status === 'BLOQUEE')
  const openBusiness = (businessAlerts.data ?? []).filter((a) => a.status !== 'ACQUITTEE')

  const doseSeries = (recos.data ?? [])
    .slice(0, 20)
    .reverse()
    .map((r) => ({
      label: new Date(r.generatedAt).toLocaleDateString('fr-FR', { day: '2-digit', month: '2-digit' }),
      value: r.validatedDoseMm ?? r.doseMm,
    }))

  const volumeByParcel = (schedule.data ?? []).map((s: ParcelSchedule) => {
    const area = parcels.data?.find((p) => p.id === s.parcelId)?.areaHa ?? 1
    return { label: s.parcelName ?? s.parcelId.slice(0, 6), value: s.doseMm * area * 10 }
  })

  const scheduleColumns: Column<ParcelSchedule>[] = [
    {
      key: 'parcel',
      header: 'Parcelle',
      render: (s) => <span className="font-medium text-slate-900">{s.parcelName ?? s.parcelId.slice(0, 8)}</span>,
    },
    {
      key: 'dose',
      header: 'Dose',
      align: 'right',
      sortValue: (s) => s.doseMm,
      render: (s) => `${s.doseMm} mm`,
    },
    {
      key: 'stress',
      header: 'Stress',
      align: 'right',
      hideOnMobile: true,
      render: (s) => (s.stressRatio == null ? '—' : `${(s.stressRatio * 100).toFixed(0)} %`),
    },
    {
      key: 'sensor',
      header: 'Sonde',
      align: 'center',
      hideOnMobile: true,
      render: (s) =>
        s.sensorStale ? (
          <span className="badge bg-rose-100 text-rose-700">périmée</span>
        ) : (
          <span className="badge bg-emerald-100 text-emerald-700">fraîche</span>
        ),
    },
    {
      key: 'status',
      header: 'Statut',
      align: 'right',
      render: (s) => (s.status ? <StatusBadge status={s.status} /> : '—'),
    },
  ]

  const mySpaces = SPACES.filter((space) => hasRole(...space.roles))

  return (
    <>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">
            Bonjour {session?.fullName || session?.email?.split('@')[0] || ''}
          </h1>
          <p className="text-sm text-slate-500">
            Vue consolidée de vos parcelles, des recommandations et de l&apos;état du modèle.
          </p>
        </div>
        <div className="flex flex-wrap gap-1">
          {session?.roles.map((role) => (
            <span key={role} className="badge bg-olive-50 text-olive-700">
              {role.replace(/_/g, ' ').toLowerCase()}
            </span>
          ))}
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat label="Exploitations" value={farms.data?.length ?? 0} hint={`${parcels.data?.length ?? 0} parcelle(s)`} />
        <Stat
          label="Recommandations"
          value={recos.data?.length ?? 0}
          hint={`${pending.length} en attente · ${blocked.length} bloquée(s)`}
          tone={blocked.length > 0 ? 'danger' : pending.length > 0 ? 'warning' : 'positive'}
        />
        <Stat
          label="Alertes métier"
          value={openBusiness.length}
          hint={openBusiness.length > 0 ? openBusiness[0].code : 'aucune alerte'}
          tone={openBusiness.length > 0 ? 'warning' : 'positive'}
        />
        <Stat
          label="Worker d'inférence"
          value={inference.data?.reachable ? 'OK' : 'KO'}
          hint={inference.data?.modelVersion ?? inference.data?.detail ?? 'vérification…'}
          tone={inference.data?.reachable ? 'positive' : 'danger'}
        />
      </div>

      {blocked.length > 0 && (
        <Notice tone="danger" title={`${blocked.length} recommandation(s) bloquée(s)`}>
          {blocked[0].blockReason ?? 'Données d’entrée insuffisantes.'} Ouvrez l&apos;espace agronome
          pour arbitrer.
        </Notice>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        <Card title="Dernières doses recommandées">
          {recos.isLoading && <Spinner />}
          {recos.error && <ErrorState error={recos.error} />}
          {doseSeries.length === 0 && !recos.isLoading && (
            <EmptyState message="Aucune recommandation générée pour le moment." />
          )}
          {doseSeries.length > 1 && <BarChart points={doseSeries} />}
          {doseSeries.length === 1 && (
            <p className="text-sm text-slate-600">
              Une seule recommandation : {doseSeries[0].value} mm le {doseSeries[0].label}.
            </p>
          )}
        </Card>

        <Card title="Économie d'eau de la campagne">
          {isMl ? (
            <>
              {quality.isLoading && <Spinner />}
              {quality.data && (
                <>
                  <div className="grid grid-cols-2 gap-4">
                    <Field label="RMSE" value={`${quality.data.metrics.rmseMm} mm`} />
                    <Field label="Couverture" value={`${quality.data.metrics.coveragePct} %`} />
                    <Field label="Biais" value={`${quality.data.metrics.biasMm} mm`} />
                    <Field label="Seuils" value={quality.data.withinThresholds ? 'respectés' : 'dépassés'} />
                  </div>
                  {alerts.data && alerts.data.length > 0 && (
                    <div className="mt-4">
                      <p className="text-sm font-medium text-slate-800">
                        {alerts.data.length} alerte(s) de qualité ouverte(s)
                      </p>
                      <p className="text-sm text-slate-500">{alerts.data[0].message}</p>
                    </div>
                  )}
                </>
              )}
            </>
          ) : (
            <CampaignBlock />
          )}
        </Card>
      </div>

      {isAgro && schedule.data && schedule.data.length > 0 && (
        <Card title="Planning 7 jours">
          {volumeByParcel.length > 0 && (
            <div className="mb-4">
              <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                Volume à mobiliser par parcelle (m³)
              </p>
              <BarChart points={volumeByParcel} unit="m³" />
            </div>
          )}
          <DataTable
            rows={schedule.data}
            columns={scheduleColumns}
            rowKey={(s) => s.parcelId}
            pageSize={5}
            searchable={(s) => s.parcelName ?? ''}
            searchPlaceholder="Filtrer les parcelles…"
          />
        </Card>
      )}

      <Card title="Accès rapides">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {mySpaces.map((space) => (
            <Link
              key={space.to}
              to={space.to}
              className="rounded-xl border border-slate-200 p-4 transition hover:border-olive-400 hover:shadow-sm"
            >
              <p className="text-sm font-medium text-slate-900">{space.label}</p>
              <p className="mt-1 text-xs text-slate-500">{space.description}</p>
            </Link>
          ))}
        </div>
      </Card>

      <Card title="Alertes métier récentes">
        {businessAlerts.isLoading && <Spinner />}
        {businessAlerts.error && <ErrorState error={businessAlerts.error} />}
        {businessAlerts.data && businessAlerts.data.length === 0 && (
          <EmptyState message="Aucune alerte remontée par les services." />
        )}
        {businessAlerts.data && businessAlerts.data.length > 0 && (
          <ul className="divide-y divide-slate-100">
            {businessAlerts.data.slice(0, 6).map((alert) => (
              <li key={alert.id} className="flex flex-wrap items-start justify-between gap-3 py-3">
                <div className="min-w-0">
                  <p className="text-sm font-medium text-slate-800">{alert.code}</p>
                  <p className="text-sm text-slate-500">{alert.message}</p>
                </div>
                <div className="flex items-center gap-2">
                  <span
                    className={`badge ${
                      alert.severity === 'CRITIQUE'
                        ? 'bg-rose-100 text-rose-700'
                        : alert.severity === 'AVERTISSEMENT'
                          ? 'bg-amber-100 text-amber-700'
                          : 'bg-slate-100 text-slate-600'
                    }`}
                  >
                    {alert.severity.toLowerCase()}
                  </span>
                  <StatusBadge status={alert.status} />
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>

      {inference.data?.reachable && (
        <div className="flex items-center gap-3 rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs text-slate-500">
          <span className="badge bg-emerald-100 text-emerald-700">worker actif</span>
          <span>
            {inference.data.modelName} · {inference.data.modelVersion} · {inference.data.featureCount} variables
          </span>
          {inference.data.rmseSeasonalMm != null && (
            <span className="ml-auto">RMSE saisonnière {inference.data.rmseSeasonalMm} mm</span>
          )}
        </div>
      )}
    </>
  )
}

function CampaignBlock() {
  const agro = useQuery({ queryKey: ['agro-indicators'], queryFn: () => analyticsApi.agroIndicators() })
  const series = agro.data
    ? [
        { label: 'Prescrit', value: agro.data.originalVolumeM3 },
        { label: 'Appliqué', value: agro.data.appliedVolumeM3 },
        { label: 'Économisé', value: agro.data.savedVolumeM3 },
      ]
    : []

  if (agro.isLoading) return <Spinner />
  if (agro.error) return <ErrorState error={agro.error} />
  if (!agro.data) return <EmptyState message="Indicateurs indisponibles." />

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-4">
        <Field label="Volume prescrit" value={`${agro.data.originalVolumeM3.toFixed(0)} m³`} />
        <Field label="Volume appliqué" value={`${agro.data.appliedVolumeM3.toFixed(0)} m³`} />
        <Field label="Économisé" value={`${agro.data.savedVolumeM3.toFixed(0)} m³`} />
        <Field label="Couverture" value={`${agro.data.coveragePct.toFixed(1)} %`} />
      </div>
      {series.some((p) => p.value > 0) && <BarChart points={series} unit="m³" />}
      {agro.data.irrigationsCount > 0 && (
        <p className="text-xs text-slate-500">
          {agro.data.irrigationsCount} irrigation(s) · dose moyenne {agro.data.avgDoseMm} mm
        </p>
      )}
    </div>
  )
}
