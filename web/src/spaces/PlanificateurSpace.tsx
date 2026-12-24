import { useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { farmApi, irrigationApi } from '../api/endpoints'
import type { Parcel, ParcelSchedule } from '../api/types'
import { BarChart, Gauge } from '../components/charts'
import { DataTable, type Column } from '../components/DataTable'
import { Tabs } from '../components/Tabs'
import { Card, EmptyState, ErrorState, Field, Notice, Spinner, Stat, StatusBadge } from '../components/ui'

const HORIZONS = [3, 7, 14] as const
const DAY = 86_400_000

export function PlanificateurSpace() {
  const [horizon, setHorizon] = useState<number>(7)
  const [parcelId, setParcelId] = useState('')
  const [tab, setTab] = useState<'campagne' | 'planning' | 'bilan'>('campagne')
  const [selected, setSelected] = useState<ParcelSchedule | null>(null)

  const farms = useQuery({ queryKey: ['farms'], queryFn: farmApi.list })
  const parcels = useQuery({
    queryKey: ['all-parcels'],
    queryFn: async () => {
      const lists = await Promise.all((farms.data ?? []).map((farm) => farmApi.parcels(farm.id)))
      return lists.flat()
    },
    enabled: !!farms.data && farms.data.length > 0,
  })

  const parcelIds = useMemo(() => (parcels.data ?? []).map((p) => p.id), [parcels.data])

  const schedule = useQuery({
    queryKey: ['schedule', parcelIds, horizon],
    queryFn: () => irrigationApi.schedule(parcelIds, horizon),
    enabled: parcelIds.length > 0,
    refetchInterval: 120_000,
  })

  const applications = useQuery({
    queryKey: ['applications-campaign'],
    queryFn: () => irrigationApi.applications(),
  })
  const balance = useQuery({
    queryKey: ['water-balance', parcelId],
    queryFn: () => irrigationApi.waterBalance(parcelId, 7),
    enabled: !!parcelId,
  })
  const rules = useQuery({ queryKey: ['safety-rules'], queryFn: irrigationApi.safetyRules })

  const parcelById = useMemo(() => {
    const map = new Map<string, Parcel>()
    ;(parcels.data ?? []).forEach((p) => map.set(p.id, p))
    return map
  }, [parcels.data])

  const volumeSeries = useMemo(() => {
    const applied = (applications.data ?? []).reduce(
      (sum, a) => sum + a.mmEquivalent * (parcelById.get(a.parcelId)?.areaHa ?? 0) * 10,
      0,
    )
    if (applied === 0) return []
    return [{ label: 'Appliqué', value: Math.round(applied) }]
  }, [applications.data, parcelById])

  const deficitSeries = useMemo(() => {
    if (!balance.data) return []
    const list = balance.data.dailyDeficitMm ?? []
    const last = balance.data.to ? new Date(balance.data.to).getTime() : Date.now()
    return list.map((value, index) => ({
      label: new Date(last - (list.length - 1 - index) * DAY).toLocaleDateString('fr-FR', {
        day: '2-digit',
        month: '2-digit',
      }),
      value,
    }))
  }, [balance.data])

  const rows = schedule.data ?? []
  const totalDose = rows.reduce((sum, r) => sum + r.doseMm, 0)
  const totalVolume = rows.reduce(
    (sum, r) => sum + r.doseMm * (parcelById.get(r.parcelId)?.areaHa ?? 0) * 10,
    0,
  )
  const atRisk = rows.filter((r) => r.sensorStale || (r.stressRatio ?? 0) >= 0.5)
  const pending = rows.filter((r) => r.status === 'EN_ATTENTE_VALIDATION')

  const columns: Column<ParcelSchedule>[] = [
    {
      key: 'parcel',
      header: 'Parcelle',
      sortValue: (r) => r.parcelName ?? r.parcelId,
      render: (r) => (
        <div>
          <span className="font-medium text-slate-900">{r.parcelName ?? r.parcelId.slice(0, 8)}</span>
          <p className="text-xs text-slate-500">
            {parcelById.get(r.parcelId)?.areaHa ?? '?'} ha ·{' '}
            {parcelById.get(r.parcelId)?.variety ?? '—'}
          </p>
        </div>
      ),
    },
    {
      key: 'dose',
      header: 'Dose',
      align: 'right',
      sortValue: (r) => r.doseMm,
      render: (r) => (
        <div>
          <span className="font-semibold text-slate-900">{r.doseMm} mm</span>
          <p className="text-xs text-slate-500">
            [{r.intervalLowMm} – {r.intervalHighMm}]
          </p>
        </div>
      ),
    },
    {
      key: 'volume',
      header: 'Volume',
      align: 'right',
      sortValue: (r) => r.doseMm * (parcelById.get(r.parcelId)?.areaHa ?? 0),
      render: (r) => {
        const area = parcelById.get(r.parcelId)?.areaHa ?? 0
        return `${(r.doseMm * area * 10).toFixed(0)} m³`
      },
    },
    {
      key: 'stress',
      header: 'Stress',
      align: 'right',
      hideOnMobile: true,
      sortValue: (r) => r.stressRatio ?? 0,
      render: (r) =>
        r.stressRatio == null ? (
          '—'
        ) : (
          <span className={r.stressRatio >= 0.5 ? 'font-semibold text-rose-600' : 'text-slate-600'}>
            {(r.stressRatio * 100).toFixed(0)} %
          </span>
        ),
    },
    {
      key: 'deficit',
      header: 'Dr / D*',
      align: 'right',
      hideOnMobile: true,
      render: (r) =>
        r.deficitDrMm == null ? '—' : `${r.deficitDrMm.toFixed(1)} / ${r.dStarMm ?? '—'} mm`,
    },
    {
      key: 'sensor',
      header: 'Sonde',
      align: 'center',
      hideOnMobile: true,
      render: (r) =>
        r.sensorStale ? (
          <span className="badge bg-rose-100 text-rose-700">périmée</span>
        ) : (
          <span className="badge bg-emerald-100 text-emerald-700">fraîche</span>
        ),
    },
    {
      key: 'status',
      header: 'Statut',
      align: 'right',
      render: (r) => (r.status ? <StatusBadge status={r.status} /> : '—'),
    },
  ]

  if (farms.isLoading) return <Spinner />
  if (farms.error) return <ErrorState error={farms.error} />

  return (
    <>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Espace planificateur</h1>
          <p className="text-sm text-slate-500">
            Planifiez les tours d&apos;eau à l&apos;échelle du périmètre, arbitrez les volumes de
            campagne et surveillez les règles de sécurité.
          </p>
        </div>
        <div className="flex items-center gap-1 rounded-lg bg-slate-100 p-1">
          {HORIZONS.map((h) => (
            <button
              key={h}
              type="button"
              onClick={() => setHorizon(h)}
              className={`rounded-md px-3 py-1.5 text-sm font-medium transition ${
                horizon === h ? 'bg-white text-olive-700 shadow-sm' : 'text-slate-600'
              }`}
            >
              {h} j
            </button>
          ))}
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat
          label="Dose totale planifiée"
          value={totalDose.toFixed(1)}
          unit="mm"
          hint={`${rows.length} parcelle(s) sur ${horizon} j`}
        />
        <Stat
          label="Volume à mobiliser"
          value={totalVolume.toFixed(0)}
          unit="m³"
          hint="dose × surface exploitée"
        />
        <Stat
          label="En attente de validation"
          value={pending.length}
          hint={pending.length > 0 ? "à arbitrer avec l'agronome" : 'aucune action requise'}
          tone={pending.length > 0 ? 'warning' : 'positive'}
        />
        <Stat
          label="Parcelles à risque"
          value={atRisk.length}
          hint={
            atRisk.length > 0
              ? atRisk
                  .slice(0, 2)
                  .map((r) => r.parcelName ?? r.parcelId.slice(0, 8))
                  .join(', ')
              : 'sonde fraîche, stress < 50 %'
          }
          tone={atRisk.length > 0 ? 'danger' : 'positive'}
        />
      </div>

      {atRisk.length > 0 && (
        <Notice
          tone="danger"
          title={`${atRisk.length} parcelle(s) nécessitent une attention immédiate`}
        >
          {atRisk.some((r) => r.sensorStale) && 'Sonde périmée : la dose repose sur le bilan hydrique seul. '}
          {atRisk.some((r) => (r.stressRatio ?? 0) >= 0.5) && 'Ratio de stress ≥ 50 % du seuil D*. '}
          Ouvrez l&apos;onglet Planning pour le détail.
        </Notice>
      )}

      <Card>
        <Tabs
          active={tab}
          onChange={(id) => setTab(id as typeof tab)}
          tabs={[
            { id: 'campagne', label: 'Campagne' },
            { id: 'planning', label: 'Planning', badge: rows.length },
            { id: 'bilan', label: 'Bilan hydrique' },
          ]}
        >
          {tab === 'campagne' && (
            <div className="space-y-5">
              {applications.isLoading && <Spinner />}
              {applications.error && <ErrorState error={applications.error} />}
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <Field label="Volume prescrit" value={`${Math.round(totalVolume)} m³`} />
                <Field
                  label="Volume appliqué"
                  value={`${volumeSeries[0]?.value ?? 0} m³`}
                />
                <Field
                  label="Écart"
                  value={`${Math.max(0, Math.round(totalVolume - (volumeSeries[0]?.value ?? 0)))} m³`}
                />
                <Field label="Irrigations déclarées" value={String(applications.data?.length ?? 0)} />
                <Field label="Dose prescrite totale" value={`${totalDose.toFixed(1)} mm`} />
                <Field
                  label="Dose moyenne"
                  value={
                    (applications.data?.length ?? 0) > 0
                      ? `${(
                          (applications.data ?? []).reduce((s, a) => s + a.mmEquivalent, 0) /
                          (applications.data?.length ?? 1)
                        ).toFixed(1)} mm`
                      : '—'
                  }
                />
                <Field label="Parcelles à risque" value={String(atRisk.length)} />
                <Field label="En attente d'arbitrage" value={String(pending.length)} />
              </div>
              {volumeSeries.some((p) => p.value > 0) && (
                <div>
                  <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Volumes de campagne (m³)
                  </p>
                  <BarChart points={volumeSeries} unit="m³" />
                </div>
              )}
            </div>
          )}

          {tab === 'planning' && (
            <div className="space-y-4">
              {schedule.isLoading && <Spinner />}
              {schedule.error && <ErrorState error={schedule.error} />}
              {rows.length === 0 && !schedule.isLoading && (
                <EmptyState message="Aucune parcelle à planifier. Créez d'abord une parcelle avec un profil agronomique." />
              )}
              {rows.length > 0 && (
                <DataTable
                  rows={rows}
                  columns={columns}
                  rowKey={(r) => r.parcelId}
                  pageSize={10}
                  onRowClick={setSelected}
                  searchable={(r) => `${r.parcelName ?? ''} ${r.modelCode ?? ''} ${r.status ?? ''}`}
                  searchPlaceholder="Filtrer par parcelle, modèle, statut…"
                />
              )}
              {selected && (
                <div className="rounded-xl border border-slate-200 p-4">
                  <div className="mb-3 flex items-start justify-between gap-3">
                    <div>
                      <p className="font-semibold text-slate-900">
                        {selected.parcelName ?? selected.parcelId}
                      </p>
                      <p className="text-xs text-slate-500">
                        modèle {selected.modelCode ?? 'nominal'} · horizon {selected.horizonDays} j
                      </p>
                    </div>
                    <button
                      type="button"
                      className="btn-ghost px-2 py-1 text-xs"
                      onClick={() => setSelected(null)}
                    >
                      Fermer
                    </button>
                  </div>
                  <Gauge
                    value={selected.deficitDrMm ?? 0}
                    max={Math.max((selected.dStarMm ?? 20) * 2, selected.deficitDrMm ?? 0)}
                    threshold={selected.dStarMm ?? undefined}
                    unit="mm"
                    label={`Déficit vs D* (${selected.dStarMm ?? '—'} mm)`}
                  />
                  <dl className="mt-4 grid grid-cols-2 gap-4 sm:grid-cols-4">
                    <Field label="Dose" value={`${selected.doseMm} mm`} />
                    <Field
                      label="Intervalle"
                      value={`${selected.intervalLowMm} – ${selected.intervalHighMm} mm`}
                    />
                    <Field
                      label="Dose cible"
                      value={selected.targetMm != null ? `${selected.targetMm} mm` : '—'}
                    />
                    <Field label="Statut" value={selected.status ?? '—'} />
                  </dl>
                </div>
              )}
            </div>
          )}

          {tab === 'bilan' && (
            <div className="space-y-4">
              {parcels.isLoading && <Spinner />}
              {parcels.error && <ErrorState error={parcels.error} />}
              {parcels.data && parcels.data.length === 0 && (
                <EmptyState message="Aucune parcelle disponible." />
              )}
              {parcels.data && parcels.data.length > 0 && (
                <div className="max-w-sm">
                  <label className="label" htmlFor="bilan-parcel">
                    Parcelle
                  </label>
                  <select
                    id="bilan-parcel"
                    className="input"
                    value={parcelId}
                    onChange={(event) => setParcelId(event.target.value)}
                  >
                    <option value="">— sélectionner —</option>
                    {parcels.data.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.name}
                      </option>
                    ))}
                  </select>
                </div>
              )}

              {!parcelId && parcels.data && parcels.data.length > 0 && (
                <EmptyState message="Choisissez une parcelle pour afficher son bilan hydrique." />
              )}
              {balance.isLoading && <Spinner />}
              {balance.error && <ErrorState error={balance.error} />}
              {balance.data && (
                <>
                  <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                    <Field label="Déficit Dr" value={`${balance.data.deficitDrMm.toFixed(1)} mm`} />
                    <Field label="ETc cumulée" value={`${balance.data.etcSumMm.toFixed(1)} mm`} />
                    <Field label="Pluie efficace" value={`${balance.data.rainPeMm.toFixed(1)} mm`} />
                    <Field label="Dose cible" value={`${balance.data.targetMm.toFixed(1)} mm`} />
                  </div>
                  <Gauge
                    value={balance.data.deficitDrMm}
                    max={Math.max(balance.data.dStarMm * 2, balance.data.deficitDrMm)}
                    threshold={balance.data.dStarMm}
                    unit="mm"
                    label={`Déficit vs seuil D* (${balance.data.dStarMm} mm)`}
                  />
                  {deficitSeries.length > 0 && (
                    <div>
                      <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                        Déficit journalier vs D* ({balance.data.dStarMm} mm)
                      </p>
                      <BarChart points={deficitSeries} threshold={balance.data.dStarMm} />
                    </div>
                  )}
                </>
              )}
            </div>
          )}
        </Tabs>
      </Card>

      <Card title="Règles de sécurité appliquées">
        {rules.isLoading && <Spinner />}
        {rules.error && <ErrorState error={rules.error} />}
        {rules.data && rules.data.length === 0 && <EmptyState message="Aucune règle paramétrée." />}
        {rules.data && rules.data.length > 0 && (
          <>
            <Notice tone="info">
              Ces garde-fous sont appliqués côté service avant toute restitution de dose : le front
              ne peut pas les contourner.
            </Notice>
            <DataTable
              rows={rules.data}
              rowKey={(r) => r.id}
              pageSize={10}
              columns={[
                {
                  key: 'code',
                  header: 'Règle',
                  render: (r) => <span className="font-medium text-slate-800">{r.code}</span>,
                },
                {
                  key: 'horizon',
                  header: 'Horizon',
                  align: 'center',
                  sortValue: (r) => r.horizonDays,
                  render: (r) => `${r.horizonDays} j`,
                },
                {
                  key: 'value',
                  header: 'Valeur',
                  align: 'right',
                  sortValue: (r) => r.value,
                  render: (r) => r.value,
                },
              ]}
            />
          </>
        )}
      </Card>
    </>
  )
}
