import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { analyticsApi, predictionApi } from '../api/endpoints'
import type { ModelVersion } from '../api/types'
import { BandChart, Sparkline } from '../components/charts'
import { DataTable, type Column } from '../components/DataTable'
import { Modal } from '../components/Modal'
import { Tabs } from '../components/Tabs'
import { Card, EmptyState, ErrorState, Field, Notice, Spinner, Stat, StatusBadge } from '../components/ui'

type VersionRow = ModelVersion & { code: string }

function formatDate(value: string | null | undefined): string {
  if (!value) return '—'
  return new Date(value).toLocaleDateString('fr-FR')
}

export function MlSpace() {
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<'sante' | 'versions' | 'alertes'>('sante')
  const [detail, setDetail] = useState<VersionRow | null>(null)

  const models = useQuery({ queryKey: ['models'], queryFn: predictionApi.models })
  const inference = useQuery({
    queryKey: ['models', 'inference'],
    queryFn: predictionApi.inferenceStatus,
    refetchInterval: 60_000,
  })
  const quality = useQuery({ queryKey: ['quality'], queryFn: () => analyticsApi.quality() })
  const drift = useQuery({ queryKey: ['drift'], queryFn: () => analyticsApi.drift() })
  const coverage = useQuery({ queryKey: ['coverage'], queryFn: () => analyticsApi.coverage() })
  const alerts = useQuery({ queryKey: ['alerts', false], queryFn: () => analyticsApi.alerts(false) })
  const calibrations = useQuery({
    queryKey: ['calibrations'],
    queryFn: () => predictionApi.calibrations(),
  })

  const codes = useMemo(() => models.data?.map((model) => model.code) ?? [], [models.data])
  const versions = useQuery({
    queryKey: ['models', 'versions', codes],
    queryFn: async () => {
      const lists = await Promise.all(codes.map((code) => predictionApi.versions(code)))
      return lists.flatMap((list, index) => list.map((version) => ({ ...version, code: codes[index] })))
    },
    enabled: codes.length > 0,
  })

  const promote = useMutation({
    mutationFn: (input: { code: string; version: string }) =>
      predictionApi.promote(input.code, input.version),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['models', 'versions'] }),
  })

  const archive = useMutation({
    mutationFn: (input: { code: string; version: string }) =>
      predictionApi.archive(input.code, input.version),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['models', 'versions'] }),
  })

  const resolve = useMutation({
    mutationFn: analyticsApi.resolveAlert,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['alerts'] }),
  })

  const evaluate = useMutation({
    mutationFn: () =>
      analyticsApi.evaluate(quality.data?.modelCode ?? codes[0] ?? 'hybrid-h7'),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['alerts'] })
      void queryClient.invalidateQueries({ queryKey: ['quality'] })
    },
  })

  const coverageSeries = useMemo(
    () =>
      (coverage.data ?? []).slice(-30).map((point) => ({
        label: formatDate(point.day),
        value: point.coveragePct,
        high: 100,
        low: point.coveragePct - point.widthMm,
      })),
    [coverage.data],
  )

  const coverageValues = useMemo(
    () => (coverage.data ?? []).slice(-30).map((point) => point.coveragePct),
    [coverage.data],
  )

  const openAlerts = (alerts.data ?? []).filter((alert) => alert.open)

  const versionColumns: Column<VersionRow>[] = [
    {
      key: 'code',
      header: 'Modèle',
      sortValue: (v) => v.code,
      render: (v) => (
        <div>
          <span className="font-medium text-slate-900">{v.code}</span>
          <p className="text-xs text-slate-500">
            {models.data?.find((m) => m.code === v.code)?.label ?? '—'}
          </p>
        </div>
      ),
    },
    {
      key: 'family',
      header: 'Famille',
      hideOnMobile: true,
      render: (v) => models.data?.find((m) => m.code === v.code)?.family ?? '—',
    },
    {
      key: 'version',
      header: 'Version',
      sortValue: (v) => v.version,
      render: (v) => <span className="font-mono text-xs">{v.version}</span>,
    },
    {
      key: 'rmse',
      header: 'RMSE',
      align: 'right',
      sortValue: (v) => v.seasonalRmseMm ?? Number.POSITIVE_INFINITY,
      render: (v) => (v.seasonalRmseMm != null ? `${v.seasonalRmseMm} mm` : '—'),
    },
    {
      key: 'coverage',
      header: 'Couverture',
      align: 'right',
      hideOnMobile: true,
      sortValue: (v) => v.seasonalCoveragePct ?? 0,
      render: (v) => (v.seasonalCoveragePct != null ? `${v.seasonalCoveragePct} %` : '—'),
    },
    {
      key: 'status',
      header: 'Statut',
      align: 'center',
      render: (v) => <StatusBadge status={v.status} />,
    },
    {
      key: 'dates',
      header: 'Promue le',
      hideOnMobile: true,
      render: (v) => formatDate(v.promotedAt),
    },
    {
      key: 'action',
      header: '',
      align: 'right',
      render: (v) => (
        <div className="flex justify-end gap-1">
          <button type="button" className="btn-ghost px-2 py-1 text-xs" onClick={() => setDetail(v)}>
            Détail
          </button>
          {v.status === 'CANDIDATE' && (
            <button
              type="button"
              className="btn-primary px-2 py-1 text-xs"
              disabled={promote.isPending}
              onClick={() => promote.mutate({ code: v.code, version: v.version })}
            >
              Promouvoir
            </button>
          )}
          {v.status === 'PROMUE' && (
            <button
              type="button"
              className="btn-ghost px-2 py-1 text-xs"
              disabled={archive.isPending}
              onClick={() => archive.mutate({ code: v.code, version: v.version })}
            >
              Archiver
            </button>
          )}
        </div>
      ),
    },
  ]

  return (
    <>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-slate-900">Modèles &amp; qualité</h1>
          <p className="text-sm text-slate-500">
            Suivi du worker d&apos;inférence OLV-3, métriques sur fenêtre glissante, couverture des
            intervalles conformes et promotion des versions candidates.
          </p>
        </div>
        <button
          type="button"
          className="btn-primary"
          disabled={evaluate.isPending}
          onClick={() => evaluate.mutate()}
        >
          {evaluate.isPending ? 'Évaluation…' : "Lancer une évaluation"}
        </button>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat
          label="RMSE"
          value={quality.data?.metrics.rmseMm ?? '—'}
          unit={quality.data ? 'mm' : undefined}
          hint={quality.data?.withinThresholds ? 'dans les seuils' : 'seuil dépassé'}
          tone={quality.data?.withinThresholds === false ? 'danger' : 'positive'}
        />
        <Stat
          label="Biais"
          value={quality.data?.metrics.biasMm ?? '—'}
          unit={quality.data ? 'mm' : undefined}
          hint={quality.data?.breaches?.length ? quality.data.breaches.join(', ') : 'aucune anomalie'}
        />
        <Stat
          label="Couverture"
          value={quality.data?.metrics.coveragePct ?? '—'}
          unit={quality.data ? '%' : undefined}
          hint="cible 90 % (intervalles conformes)"
          tone={(quality.data?.metrics.coveragePct ?? 100) < 85 ? 'warning' : 'positive'}
        />
        <Stat
          label="Dérive KS (p)"
          value={drift.data?.measure.pValue?.toFixed(3) ?? '—'}
          hint={drift.data?.degraded ? 'dérive significative' : 'distribution stable'}
          tone={drift.data?.degraded ? 'danger' : 'positive'}
        />
      </div>

      {openAlerts.length > 0 && (
        <Notice tone="danger" title={`${openAlerts.length} alerte(s) de qualité ouverte(s)`}>
          {openAlerts[0].message}
          {openAlerts.length > 1 && ` (+${openAlerts.length - 1} autre(s))`}
        </Notice>
      )}

      <Card title="Worker d'inférence (artefacts OLV-3)">
        {inference.isLoading && <Spinner />}
        {inference.error && <ErrorState error={inference.error} />}
        {inference.data && (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center gap-3">
              <span
                className={
                  inference.data.reachable
                    ? 'badge bg-emerald-100 text-emerald-700'
                    : 'badge bg-amber-100 text-amber-700'
                }
              >
                {inference.data.reachable ? 'opérationnel' : 'indisponible'}
              </span>
              <span
                className={
                  inference.data.enabled
                    ? 'badge bg-slate-100 text-slate-600'
                    : 'badge bg-slate-100 text-slate-400'
                }
              >
                ML {inference.data.enabled ? 'activé' : 'désactivé'}
              </span>
              <span className="text-sm text-slate-500">{inference.data.detail}</span>
            </div>

            {inference.data.reachable ? (
              <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <Field label="Modèle servi" value={inference.data.modelName ?? '—'} />
                <Field label="Version entraînée" value={inference.data.modelVersion ?? '—'} />
                <Field label="Variables d'entrée" value={String(inference.data.featureCount)} />
                <Field label="Météo d'entraînement" value={inference.data.weatherSource ?? '—'} />
                <Field label="Période d'entraînement" value={inference.data.trainedOn ?? '—'} />
                <Field
                  label="RMSE saisonnière"
                  value={inference.data.rmseSeasonalMm != null ? `${inference.data.rmseSeasonalMm} mm` : '—'}
                />
                <Field
                  label="Quantiles conformes"
                  value={
                    calibrations.data && calibrations.data.length > 0
                      ? calibrations.data
                          .map((c) => `${c.strategy}@${c.level} → ${c.quantileMm} mm`)
                          .slice(0, 3)
                          .join(' · ')
                      : '—'
                  }
                />
                <Field label="Dernier run" value={calibrations.data?.[0] ? formatDate(calibrations.data[0].windowEnd) : '—'} />
              </dl>
            ) : (
              <Notice tone="warning">
                Les prévisions retombent sur le bilan FAO-56 local tant que le worker est arrêté. La
                traçabilité des recommandations indique alors <code>computationMode = DEGRADE_FAO_SONDE</code>.
              </Notice>
            )}
          </div>
        )}
      </Card>

      {coverageValues.length > 1 && (
        <Card title="Couverture des intervalles (30 derniers jours)">
          <div className="flex items-start justify-between gap-4">
            <div>
              <p className="text-2xl font-semibold text-slate-900">
                {(coverageValues.reduce((a, b) => a + b, 0) / coverageValues.length).toFixed(1)} %
              </p>
              <p className="text-xs text-slate-500">moyenne glissante</p>
            </div>
            <div className="w-40">
              <Sparkline values={coverageValues} />
            </div>
          </div>
          <div className="mt-4">
            <BandChart points={coverageSeries} unit="%" threshold={{ value: 90, label: 'cible 90 %' }} />
          </div>
        </Card>
      )}

      <Card>
        <Tabs
          active={tab}
          onChange={(id) => setTab(id as typeof tab)}
          tabs={[
            { id: 'sante', label: 'Santé modèle' },
            { id: 'versions', label: 'Versions', badge: versions.data?.length ?? 0 },
            { id: 'alertes', label: 'Alertes', badge: openAlerts.length },
          ]}
        >
          {tab === 'sante' && (
            <div className="space-y-4">
              {quality.isLoading && <Spinner />}
              {quality.error && <ErrorState error={quality.error} />}
              {quality.data && (
                <>
                  <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                    <Field label="Fenêtre" value={`${formatDate(quality.data.from)} → ${formatDate(quality.data.to)}`} />
                    <Field label="Modèle" value={quality.data.modelCode ?? '—'} />
                    <Field label="Seuils" value={quality.data.withinThresholds ? 'respectés' : 'dépassés'} />
                    <Field label="Écarts" value={quality.data.breaches.length ? quality.data.breaches.join(', ') : '—'} />
                  </div>
                  {drift.data && (
                    <div className="rounded-xl bg-slate-50 p-4">
                      <p className="mb-3 text-xs font-semibold uppercase tracking-wide text-slate-500">
                        Test de Kolmogorov-Smirnov
                      </p>
                      <dl className="grid gap-4 sm:grid-cols-4">
                        <Field label="Statistique" value={drift.data.measure.statistic.toFixed(4)} />
                        <Field label="p-value" value={drift.data.measure.pValue.toFixed(4)} />
                        <Field label="Échantillon" value={String(drift.data.measure.sampleSize)} />
                        <Field label="Verdict" value={drift.data.degraded ? 'dérive détectée' : 'stable'} />
                      </dl>
                    </div>
                  )}
                </>
              )}
            </div>
          )}

          {tab === 'versions' && (
            <div className="space-y-4">
              {(models.isLoading || versions.isLoading) && <Spinner />}
              {models.error && <ErrorState error={models.error} />}
              {versions.error && <ErrorState error={versions.error} />}
              {models.data && models.data.length === 0 && (
                <EmptyState message="Aucun modèle enregistré." />
              )}
              {versions.data && versions.data.length > 0 && (
                <DataTable
                  rows={versions.data}
                  columns={versionColumns}
                  rowKey={(v) => `${v.code}-${v.version}`}
                  pageSize={10}
                  searchable={(v) => `${v.code} ${v.version} ${v.status}`}
                  searchPlaceholder="Filtrer par modèle, version, statut…"
                />
              )}
              {models.data && models.data.length > 0 && versions.data && versions.data.length === 0 && (
                <EmptyState message="Aucune version enregistrée pour ces modèles." />
              )}
            </div>
          )}

          {tab === 'alertes' && (
            <div className="space-y-4">
              {alerts.isLoading && <Spinner />}
              {alerts.error && <ErrorState error={alerts.error} />}
              {alerts.data && alerts.data.length === 0 && <EmptyState message="Aucune alerte." />}
              {alerts.data && alerts.data.length > 0 && (
                <ul className="divide-y divide-slate-100">
                  {alerts.data.map((alert) => (
                    <li key={alert.id} className="flex flex-wrap items-start justify-between gap-3 py-3">
                      <div className="min-w-0">
                        <p className="text-sm font-medium text-slate-800">
                          {alert.modelCode} · {alert.metric}{' '}
                          <span className="text-slate-500">
                            ({alert.value} / seuil {alert.threshold})
                          </span>
                        </p>
                        <p className="text-sm text-slate-500">{alert.message}</p>
                        <p className="text-xs text-slate-400">
                          levée le {formatDate(alert.raisedAt)}
                          {alert.modelVersion ? ` · version ${alert.modelVersion}` : ''}
                        </p>
                      </div>
                      {alert.open ? (
                        <button
                          type="button"
                          className="btn-ghost px-2 py-1 text-xs"
                          disabled={resolve.isPending}
                          onClick={() => resolve.mutate(alert.id)}
                        >
                          Résoudre
                        </button>
                      ) : (
                        <span className="badge bg-emerald-100 text-emerald-700">résolue</span>
                      )}
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}
        </Tabs>
      </Card>

      <Modal
        open={!!detail}
        title={detail ? `${detail.code} · ${detail.version}` : ''}
        onClose={() => setDetail(null)}
      >
        {detail && (
          <div className="space-y-4">
            <dl className="grid gap-4 sm:grid-cols-2">
              <Field label="Statut" value={detail.status} />
              <Field label="Famille" value={models.data?.find((m) => m.code === detail.code)?.family ?? '—'} />
              <Field label="RMSE saisonnière" value={detail.seasonalRmseMm != null ? `${detail.seasonalRmseMm} mm` : '—'} />
              <Field label="Couverture saisonnière" value={detail.seasonalCoveragePct != null ? `${detail.seasonalCoveragePct} %` : '—'} />
              <Field label="Run MLflow" value={detail.mlflowRunId ?? '—'} />
              <Field label="Graine simulation" value={detail.simulationSeed != null ? String(detail.simulationSeed) : '—'} />
              <Field label="Graine entraînement" value={detail.trainingSeed != null ? String(detail.trainingSeed) : '—'} />
              <Field label="Créée le" value={formatDate(detail.createdAt)} />
              <Field label="Promue le" value={formatDate(detail.promotedAt)} />
            </dl>
            <Notice tone="info">
              La propagation d&apos;une promotion vers le worker d&apos;inférence prend quelques
              secondes ; les recommandations existantes conservent leur version d&apos;origine pour la
              traçabilité.
            </Notice>
            <div className="flex justify-end">
              <button type="button" className="btn-ghost" onClick={() => setDetail(null)}>
                Fermer
              </button>
            </div>
          </div>
        )}
      </Modal>
    </>
  )
}
