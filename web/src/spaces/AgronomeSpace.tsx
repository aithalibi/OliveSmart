import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { alertApi, farmApi, irrigationApi, sensorApi } from '../api/endpoints'
import type {
  AlertView,
  DecisionHumaine,
  Parcel,
  ParcelSchedule,
  Recommendation,
  RecommendationTrace,
} from '../api/types'
import { BandChart, Gauge } from '../components/charts'
import { DataTable, type Column } from '../components/DataTable'
import { Modal } from '../components/Modal'
import { Tabs } from '../components/Tabs'
import { Timeline, type StepState, type TimelineStep } from '../components/Timeline'
import { Card, EmptyState, ErrorState, Field, Notice, Spinner, Stat, StatusBadge } from '../components/ui'

const RULE_STATE: Record<string, StepState> = {
  PASSEE: 'done',
  AJUSTEE: 'active',
  BLOQUANTE: 'blocked',
}

function formatDate(value: string | null | undefined): string {
  if (!value) return '—'
  return new Date(value).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' })
}

/** Convertit la trace du service en étapes lisibles par un agronome. */
function traceSteps(trace: RecommendationTrace): TimelineStep[] {
  const r = trace.recommendation

  const steps: TimelineStep[] = [
    {
      title: 'Collecte des signaux',
      detail: trace.inputs.join(' · '),
      state: 'done',
      meta: 'météo · sonde · parcelle',
    },
    {
      title: `Modèle ${r.modelCode ?? 'nominal'} ${r.modelVersion ?? ''}`.trim(),
      detail: `Horizon ${r.horizonDays} j · ${
        r.computationMode === 'DEGRADE_FAO_SONDE' ? 'calcul dégradé (FAO-56)' : 'mode nominal'
      }`,
      state: r.computationMode === 'DEGRADE_FAO_SONDE' ? 'active' : 'done',
      meta: 'prediction-service',
    },
    {
      title: 'Dose proposée et intervalle',
      detail: `${r.doseMm} mm [${r.intervalLowMm} – ${r.intervalHighMm}] mm`,
      state: 'done',
    },
    ...trace.security.map<TimelineStep>((rule) => ({
      title: rule.rule.replace(/_/g, ' ').toLowerCase(),
      detail: rule.detail,
      state: RULE_STATE[rule.outcome] ?? 'pending',
      badge: <StatusBadge status={rule.outcome} />,
      meta: 'règle de sécurité',
    })),
  ]

  if (r.blockReason) {
    steps.push({ title: 'Blocage', detail: r.blockReason, state: 'blocked' })
  }
  if (r.decidedAt) {
    steps.push({
      title: `Décision agronome : ${r.status}`,
      detail: r.decisionComment ?? 'aucun commentaire',
      state: 'done',
      meta: formatDate(r.decidedAt),
    })
  } else {
    steps.push({
      title: 'En attente de validation',
      detail: 'La dose ne sera appliquée qu’après décision explicite.',
      state: 'active',
    })
  }
  return steps
}

function TracePanel({ id }: { id: string }) {
  const trace = useQuery({
    queryKey: ['recommendation-trace', id],
    queryFn: () => irrigationApi.trace(id),
  })
  if (trace.isLoading) return <Spinner label="Chargement de la traçabilité…" />
  if (trace.error) return <ErrorState error={trace.error} />
  if (!trace.data) return null

  const r = trace.data.recommendation
  return (
    <div className="space-y-5">
      <div>
        <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
          Intervalle de confiance autour de la dose
        </p>
        <BandChart
          points={[
            { label: 'bas', value: r.intervalLowMm },
            { label: 'dose', value: r.doseMm, low: r.intervalLowMm, high: r.intervalHighMm },
            { label: 'haut', value: r.intervalHighMm },
          ]}
          ariaLabel="Intervalle conformal de la dose"
        />
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        <div className="rounded-xl bg-slate-50 p-4">
          <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Entrées du calcul</p>
          <ul className="space-y-1 font-mono text-xs text-slate-600">
            {trace.data.inputs.map((line) => (
              <li key={line}>{line}</li>
            ))}
          </ul>
        </div>
        <div className="rounded-xl bg-slate-50 p-4">
          <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Résumé</p>
          <dl className="grid grid-cols-2 gap-3">
            <Field label="Dose" value={`${r.doseMm} mm`} />
            <Field label="Modèle" value={r.modelCode ?? 'nominal'} />
            <Field label="Version" value={r.modelVersion ?? '—'} />
            <Field label="Horizon" value={`${r.horizonDays} j`} />
          </dl>
        </div>
      </div>

      <div>
        <p className="mb-3 text-xs font-semibold uppercase tracking-wide text-slate-500">Chaîne de décision</p>
        <Timeline steps={traceSteps(trace.data)} />
      </div>
    </div>
  )
}

function DecisionForm({
  recommendation,
  onSubmit,
  pending,
}: {
  recommendation: Recommendation
  onSubmit: (decision: DecisionHumaine, doseMm?: number, comment?: string) => void
  pending: boolean
}) {
  const [comment, setComment] = useState('')
  const [dose, setDose] = useState(String(recommendation.doseMm))
  const ceiling = 9 * recommendation.horizonDays

  return (
    <div className="space-y-4">
      <Notice tone="info">
        Dose proposée <strong>{recommendation.doseMm} mm</strong> — plafond réglementaire 9 mm/j ×{' '}
        {recommendation.horizonDays} j = <strong>{ceiling} mm</strong>.
      </Notice>

      <Gauge value={recommendation.doseMm} max={ceiling} unit="mm" label="Dose vs plafond" />

      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="dose-adjust">
            Dose retenue (mm)
          </label>
          <input
            id="dose-adjust"
            type="number"
            className="input"
            min="0"
            max={ceiling}
            step="0.5"
            value={dose}
            onChange={(event) => setDose(event.target.value)}
          />
        </div>
        <div>
          <label className="label" htmlFor="decision-comment">
            Observation de terrain
          </label>
          <input
            id="decision-comment"
            className="input"
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            placeholder="Ex. sol ressuyé après la pluie du 18/12"
          />
        </div>
      </div>

      <div className="flex flex-wrap justify-end gap-2">
        <button
          type="button"
          className="btn-ghost"
          disabled={pending}
          onClick={() => onSubmit('REJETEE', undefined, comment)}
        >
          Rejeter
        </button>
        <button
          type="button"
          className="btn-ghost"
          disabled={pending}
          onClick={() => onSubmit('MODIFIEE', Number(dose), comment)}
        >
          Ajuster à {Number(dose).toFixed(1)} mm
        </button>
        <button
          type="button"
          className="btn-primary"
          disabled={pending}
          onClick={() => onSubmit('VALIDEE', undefined, comment)}
        >
          Valider {recommendation.doseMm} mm
        </button>
      </div>
    </div>
  )
}

function SensorHealth({ parcels }: { parcels: Parcel[] }) {
  const [selected, setSelected] = useState('')
  const parcelId = selected || parcels[0]?.id || ''
  const freshness = useQuery({
    queryKey: ['freshness', parcelId],
    queryFn: () => sensorApi.freshness(parcelId),
    enabled: !!parcelId,
    refetchInterval: 60_000,
  })

  if (parcels.length === 0) return <EmptyState message="Aucune parcelle rattachée." />

  return (
    <div className="space-y-4">
      <div>
        <label className="label" htmlFor="sensor-parcel">
          Parcelle
        </label>
        <select
          id="sensor-parcel"
          className="input max-w-sm"
          value={parcelId}
          onChange={(event) => setSelected(event.target.value)}
        >
          {parcels.map((p) => (
            <option key={p.id} value={p.id}>
              {p.name}
            </option>
          ))}
        </select>
      </div>

      {freshness.isLoading && <Spinner />}
      {freshness.error && <ErrorState error={freshness.error} />}
      {freshness.data && (
        <>
          {freshness.data.anyStale ? (
            <Notice tone="danger" title="Sonde périmée">
              Aucune mesure exploitable : au-delà de 3 jours sans donnée, la recommandation est bloquée.
            </Notice>
          ) : (
            <Notice tone="positive" title="Sonde opérationnelle">
              Dernière mesure il y a {freshness.data.mostRecentAgeHours} h — les recommandations exploitent
              les données terrain.
            </Notice>
          )}

          {freshness.data.sensors.length === 0 ? (
            <EmptyState message="Aucune sonde installée sur cette parcelle." />
          ) : (
            <ul className="divide-y divide-slate-100">
              {freshness.data.sensors.map((sensor) => (
                <li key={sensor.sensorId} className="flex flex-wrap items-center justify-between gap-3 py-3 text-sm">
                  <div>
                    <p className="font-medium text-slate-800">{sensor.serial ?? sensor.sensorId.slice(0, 8)}</p>
                    <p className="text-xs text-slate-500">
                      dernière mesure {formatDate(sensor.lastMeasuredAt)} · il y a {sensor.ageHours} h
                    </p>
                  </div>
                  <div className="flex items-center gap-4">
                    <div className="text-right">
                      <p className="text-xs text-slate-500">Humidité</p>
                      <p className="font-semibold text-slate-800">
                        {sensor.humidityPct != null ? `${sensor.humidityPct.toFixed(1)} %` : '—'}
                      </p>
                    </div>
                    <div className="text-right">
                      <p className="text-xs text-slate-500">Température</p>
                      <p className="font-semibold text-slate-800">
                        {sensor.temperatureC != null ? `${sensor.temperatureC.toFixed(1)} °C` : '—'}
                      </p>
                    </div>
                    <span
                      className={`badge ${sensor.stale ? 'bg-rose-100 text-rose-700' : 'bg-emerald-100 text-emerald-700'}`}
                    >
                      {sensor.stale ? 'périmée' : 'fraîche'}
                    </span>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </div>
  )
}

export function AgronomeSpace() {
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<'validation' | 'parcelles' | 'alertes' | 'sondes'>('validation')
  const [detail, setDetail] = useState<Recommendation | null>(null)
  const [decision, setDecision] = useState<Recommendation | null>(null)
  const [error, setError] = useState<string | null>(null)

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
  const alerts = useQuery({ queryKey: ['alerts-all'], queryFn: () => alertApi.list() })

  const parcelIds = useMemo(() => (parcels.data ?? []).map((p) => p.id), [parcels.data])
  const schedule = useQuery({
    queryKey: ['schedule', parcelIds],
    queryFn: () => irrigationApi.schedule(parcelIds),
    enabled: parcelIds.length > 0,
  })

  const pending =
    recos.data?.filter((r) => r.status === 'EN_ATTENTE_VALIDATION' || r.status === 'BLOQUEE') ?? []
  const blocked = recos.data?.filter((r) => r.status === 'BLOQUEE') ?? []
  const openAlerts = alerts.data?.filter((a) => a.status !== 'RESOLUE') ?? []
  const staleParcels = (schedule.data ?? []).filter((s) => s.sensorStale)

  const decide = useMutation({
    mutationFn: (input: { id: string; decision: DecisionHumaine; doseMm?: number; comment?: string }) =>
      irrigationApi.decide(input.id, input.decision, input.doseMm, input.comment),
    onSuccess: () => {
      setDecision(null)
      setDetail(null)
      setError(null)
      void queryClient.invalidateQueries({ queryKey: ['recommendations'] })
      void queryClient.invalidateQueries({ queryKey: ['schedule'] })
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : 'Décision refusée'),
  })

  const acknowledge = useMutation({
    mutationFn: alertApi.acknowledge,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['alerts-all'] }),
  })

  const parcelName = (id: string) => parcels.data?.find((p) => p.id === id)?.name ?? id.slice(0, 8)

  const recommendationColumns: Column<Recommendation>[] = [
    {
      key: 'parcel',
      header: 'Parcelle',
      sortValue: (r) => parcelName(r.parcelId),
      render: (r) => <span className="font-medium text-slate-800">{parcelName(r.parcelId)}</span>,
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
      key: 'model',
      header: 'Modèle',
      hideOnMobile: true,
      render: (r) => (
        <div>
          <span className="text-slate-700">{r.modelCode ?? 'nominal'}</span>
          {r.computationMode === 'DEGRADE_FAO_SONDE' && (
            <span className="ml-2 badge bg-amber-100 text-amber-700">dégradé</span>
          )}
        </div>
      ),
    },
    {
      key: 'horizon',
      header: 'Horizon',
      align: 'center',
      hideOnMobile: true,
      render: (r) => `${r.horizonDays} j`,
    },
    { key: 'status', header: 'Statut', render: (r) => <StatusBadge status={r.status} /> },
    {
      key: 'generated',
      header: 'Générée le',
      hideOnMobile: true,
      sortValue: (r) => r.generatedAt,
      render: (r) => <span className="text-xs text-slate-500">{formatDate(r.generatedAt)}</span>,
    },
    {
      key: 'actions',
      header: '',
      align: 'right',
      render: (r) => (
        <div className="flex justify-end gap-1">
          <button type="button" className="btn-ghost px-2 py-1 text-xs" onClick={() => setDetail(r)}>
            Traçabilité
          </button>
          {(r.status === 'EN_ATTENTE_VALIDATION' || r.status === 'BLOQUEE') && (
            <button
              type="button"
              className="btn-primary px-2 py-1 text-xs"
              onClick={() => {
                setError(null)
                setDecision(r)
              }}
            >
              Décider
            </button>
          )}
        </div>
      ),
    },
  ]

  const scheduleColumns: Column<ParcelSchedule>[] = [
    {
      key: 'name',
      header: 'Parcelle',
      sortValue: (s) => s.parcelName ?? '',
      render: (s) => (
        <span className="font-medium text-slate-800">{s.parcelName ?? s.parcelId.slice(0, 8)}</span>
      ),
    },
    {
      key: 'status',
      header: 'Dernière reco.',
      render: (s) =>
        s.status ? <StatusBadge status={s.status} /> : <span className="text-xs text-slate-400">aucune</span>,
    },
    {
      key: 'dose',
      header: 'Dose',
      align: 'right',
      sortValue: (s) => s.doseMm,
      render: (s) => (s.status ? `${s.doseMm} mm` : '—'),
    },
    {
      key: 'deficit',
      header: 'Déficit Dr',
      align: 'right',
      hideOnMobile: true,
      sortValue: (s) => s.deficitDrMm ?? 0,
      render: (s) => (s.deficitDrMm != null ? `${s.deficitDrMm} mm` : '—'),
    },
    {
      key: 'stress',
      header: 'Stress',
      align: 'right',
      hideOnMobile: true,
      sortValue: (s) => s.stressRatio ?? 0,
      render: (s) => {
        if (s.stressRatio == null) return '—'
        const tone =
          s.stressRatio >= 1 ? 'text-rose-600' : s.stressRatio >= 0.5 ? 'text-amber-600' : 'text-emerald-600'
        return <span className={`font-semibold ${tone}`}>{(s.stressRatio * 100).toFixed(0)} %</span>
      },
    },
    {
      key: 'sensor',
      header: 'Sonde',
      render: (s) =>
        s.sensorStale ? (
          <span className="badge bg-rose-100 text-rose-700">muette</span>
        ) : (
          <span className="badge bg-emerald-100 text-emerald-700">fraîche</span>
        ),
    },
  ]

  const alertColumns: Column<AlertView>[] = [
    { key: 'severity', header: 'Gravité', render: (a) => <StatusBadge status={a.severity} /> },
    {
      key: 'code',
      header: 'Code',
      render: (a) => <span className="font-mono text-xs text-slate-700">{a.code}</span>,
    },
    { key: 'message', header: 'Message', render: (a) => <span className="text-slate-600">{a.message}</span> },
    {
      key: 'parcel',
      header: 'Parcelle',
      hideOnMobile: true,
      render: (a) => (a.parcelId ? parcelName(a.parcelId) : '—'),
    },
    {
      key: 'raised',
      header: 'Émise le',
      hideOnMobile: true,
      sortValue: (a) => a.raisedAt,
      render: (a) => <span className="text-xs text-slate-500">{formatDate(a.raisedAt)}</span>,
    },
    { key: 'status', header: 'Statut', render: (a) => <StatusBadge status={a.status} /> },
    {
      key: 'action',
      header: '',
      align: 'right',
      render: (a) =>
        a.status === 'OUVERTE' ? (
          <button
            type="button"
            className="btn-ghost px-2 py-1 text-xs"
            disabled={acknowledge.isPending}
            onClick={() => acknowledge.mutate(a.id)}
          >
            Acquitter
          </button>
        ) : null,
    },
  ]

  return (
    <>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Espace agronome</h1>
          <p className="text-sm text-slate-500">
            Pilotez la validation des doses, surveillez le stress hydrique et l’état des sondes.
          </p>
        </div>
        <button
          type="button"
          className="btn-ghost"
          onClick={() => {
            void queryClient.invalidateQueries({ queryKey: ['recommendations'] })
            void queryClient.invalidateQueries({ queryKey: ['schedule'] })
            void queryClient.invalidateQueries({ queryKey: ['alerts-all'] })
          }}
        >
          Rafraîchir
        </button>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat
          label="À valider"
          value={pending.filter((r) => r.status === 'EN_ATTENTE_VALIDATION').length}
          hint="Décision agronome requise"
          tone={pending.length > 0 ? 'warning' : 'positive'}
        />
        <Stat
          label="Bloquées"
          value={blocked.length}
          hint="Sonde muette ou données manquantes"
          tone={blocked.length > 0 ? 'danger' : 'positive'}
        />
        <Stat
          label="Parcelles suivies"
          value={schedule.data?.length ?? parcels.data?.length ?? 0}
          hint={`${staleParcels.length} sans sonde fraîche`}
          tone={staleParcels.length > 0 ? 'warning' : 'positive'}
        />
        <Stat
          label="Alertes ouvertes"
          value={openAlerts.length}
          hint="Exploitation & qualité"
          tone={openAlerts.length > 0 ? 'danger' : 'positive'}
        />
      </div>

      <Card>
        <Tabs
          active={tab}
          onChange={(id) => setTab(id as typeof tab)}
          tabs={[
            { id: 'validation', label: 'File de validation', badge: pending.length },
            { id: 'parcelles', label: 'Planning parcelles', badge: schedule.data?.length ?? 0 },
            { id: 'alertes', label: 'Alertes', badge: openAlerts.length },
            { id: 'sondes', label: 'Santé des sondes', badge: staleParcels.length },
          ]}
        >
          {tab === 'validation' && (
            <>
              {recos.isLoading && <Spinner />}
              {recos.error && <ErrorState error={recos.error} />}
              {recos.data && pending.length === 0 && (
                <EmptyState message="Aucune recommandation en attente de décision." />
              )}
              {pending.length > 0 && (
                <DataTable
                  rows={pending}
                  columns={recommendationColumns}
                  rowKey={(r) => r.id}
                  searchable={(r) => `${parcelName(r.parcelId)} ${r.modelCode ?? ''} ${r.status}`}
                  searchPlaceholder="Filtrer par parcelle, modèle…"
                  pageSize={8}
                  onRowClick={(r) => setDetail(r)}
                />
              )}
              {error && <Notice tone="danger">{error}</Notice>}
            </>
          )}

          {tab === 'parcelles' && (
            <>
              {schedule.isLoading && <Spinner />}
              {schedule.error && <ErrorState error={schedule.error} />}
              {schedule.data && schedule.data.length === 0 && <EmptyState message="Aucune parcelle à suivre." />}
              {schedule.data && schedule.data.length > 0 && (
                <DataTable
                  rows={schedule.data}
                  columns={scheduleColumns}
                  rowKey={(s) => s.parcelId}
                  searchable={(s) => s.parcelName ?? s.parcelId}
                  searchPlaceholder="Filtrer les parcelles…"
                />
              )}
            </>
          )}

          {tab === 'alertes' && (
            <>
              {alerts.isLoading && <Spinner />}
              {alerts.error && <ErrorState error={alerts.error} />}
              {alerts.data && alerts.data.length === 0 && <EmptyState message="Aucune alerte enregistrée." />}
              {alerts.data && alerts.data.length > 0 && (
                <DataTable
                  rows={alerts.data}
                  columns={alertColumns}
                  rowKey={(a) => a.id}
                  searchable={(a) => `${a.code} ${a.message} ${a.severity}`}
                  searchPlaceholder="Filtrer les alertes…"
                />
              )}
            </>
          )}

          {tab === 'sondes' && <SensorHealth parcels={parcels.data ?? []} />}
        </Tabs>
      </Card>

      <Modal
        open={!!detail}
        title="Traçabilité de la recommandation"
        onClose={() => setDetail(null)}
        width="max-w-3xl"
      >
        {detail && <TracePanel id={detail.id} />}
      </Modal>

      <Modal
        open={!!decision}
        title={
          decision ? `Décision — ${parcelName(decision.parcelId)} (${decision.doseMm} mm)` : 'Décision'
        }
        onClose={() => setDecision(null)}
      >
        {decision && (
          <DecisionForm
            recommendation={decision}
            pending={decide.isPending}
            onSubmit={(d, doseMm, comment) => decide.mutate({ id: decision.id, decision: d, doseMm, comment })}
          />
        )}
        {error && <Notice tone="danger">{error}</Notice>}
      </Modal>
    </>
  )
}
