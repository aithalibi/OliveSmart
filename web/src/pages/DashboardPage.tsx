import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { farmApi, irrigationApi } from '../api/endpoints'
import { ROLE_LABELS, type ParcelSchedule } from '../api/types'
import { useAuth } from '../auth/AuthProvider'
import { BarChart } from '../components/charts'
import { DataTable, type Column } from '../components/DataTable'
import { Card, EmptyState, ErrorState, Field, Notice, Spinner, Stat, StatusBadge } from '../components/ui'

const SPACES = [
  { to: '/exploitant', label: 'Espace exploitant', roles: ['EXPLOITANT', 'ADMIN'], description: 'Parcelles, bilan hydrique, irrigations réalisées.' },
  { to: '/agronome', label: 'Espace agronome', roles: ['AGRONOME', 'ADMIN'], description: 'Validation des doses et traçabilité des décisions.' },
  { to: '/planificateur', label: 'Espace planificateur', roles: ['PLANIFICATEUR', 'ADMIN'], description: 'Planning des tours d’eau et volumes de campagne.' },
  { to: '/ml', label: 'Moteur ML', roles: ['ML_ENGINEER', 'ADMIN'], description: "État du worker d'inférence et garde-fous appliqués." },
  { to: '/admin', label: 'Administration', roles: ['ADMIN'], description: 'Utilisateurs, rôles et exploitation.' },
] as const

export function DashboardPage() {
  const { hasRole, session } = useAuth()
  const isAgro = hasRole('AGRONOME', 'PLANIFICATEUR', 'ADMIN')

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
  const modelStatus = useQuery({
    queryKey: ['model-status'],
    queryFn: irrigationApi.modelStatus,
    refetchInterval: 120_000,
  })

  const pending = (recos.data ?? []).filter((r) => r.status === 'EN_ATTENTE_VALIDATION')
  const blocked = (recos.data ?? []).filter((r) => r.status === 'BLOQUEE')
  const mlShare = (() => {
    const list = recos.data ?? []
    if (list.length === 0) return null
    return Math.round((list.filter((r) => r.predictionSource === 'ML').length / list.length) * 100)
  })()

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
          {(session?.roles ?? [])
            .filter((role) => role !== 'SERVICE')
            .map((role) => (
              <span key={role} className="badge bg-olive-50 text-olive-700">
                {ROLE_LABELS[role]}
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
          label="Traitement ML"
          value={mlShare != null ? `${mlShare} %` : '—'}
          hint={mlShare != null ? 'des doses produites par le modèle' : 'aucune recommandation'}
          tone={mlShare != null && mlShare < 100 ? 'warning' : 'positive'}
        />
        <Stat
          label="Moteur d'inférence"
          value={modelStatus.data?.activeSource === 'ML' ? 'OK' : 'KO'}
          hint={
            modelStatus.data?.modelVersion ??
            modelStatus.data?.detail ??
            'vérification…'
          }
          tone={modelStatus.data?.workerReachable ? 'positive' : 'danger'}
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

        <Card title="Provenance des doses">
          <CampaignBlock />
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

      <Card title="Alertes de sécurité appliquées">
        <ul className="divide-y divide-slate-100">
          {(recos.data ?? [])
            .filter((r) => r.blockReason)
            .slice(0, 6)
            .map((r) => (
              <li
                key={r.id}
                className="flex flex-wrap items-start justify-between gap-3 py-3"
              >
                <div className="min-w-0">
                  <p className="text-sm font-medium text-slate-800">{r.parcelId.slice(0, 8)}</p>
                  <p className="text-sm text-slate-500">{r.blockReason}</p>
                </div>
                <StatusBadge status={r.status} />
              </li>
            ))}
        </ul>
        {(recos.data ?? []).every((r) => !r.blockReason) && (
          <EmptyState message="Aucune recommandation bloquée par les garde-fous." />
        )}
      </Card>

      {modelStatus.data && (
        <div className="flex items-center gap-3 rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs text-slate-500">
          <span
            className={
              modelStatus.data.workerReachable
                ? 'badge bg-emerald-100 text-emerald-700'
                : 'badge bg-amber-100 text-amber-700'
            }
          >
            {modelStatus.data.workerReachable ? 'worker actif' : 'repli FAO-56'}
          </span>
          <span>
            {modelStatus.data.modelVersion ?? 'version inconnue'} ·{' '}
            {modelStatus.data.featureCount} variables
          </span>
          <span className="ml-auto">{modelStatus.data.detail}</span>
        </div>
      )}
    </>
  )
}

function CampaignBlock() {
  const recos = useQuery({ queryKey: ['recommendations'], queryFn: () => irrigationApi.list() })
  const list = recos.data ?? []
  const ml = list.filter((r) => r.predictionSource === 'ML').length
  const fallback = list.length - ml
  const series = [
    { label: 'ML', value: ml },
    { label: 'FAO-56', value: fallback },
  ]

  if (recos.isLoading) return <Spinner />
  if (recos.error) return <ErrorState error={recos.error} />
  if (list.length === 0) return <EmptyState message="Aucune recommandation disponible." />

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-4">
        <Field label="Doses ML" value={String(ml)} />
        <Field label="Replis FAO-56" value={String(fallback)} />
      </div>
      {list.length > 0 && <BarChart points={series} />}
      <p className="text-xs text-slate-500">
        Un repli apparaît lorsque le worker d&apos;inférence est injoignable ou que la sonde est trop
        ancienne.
      </p>
    </div>
  )
}
