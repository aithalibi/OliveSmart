import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { analyticsApi, predictionApi } from '../api/endpoints'
import { Card, EmptyState, ErrorState, Spinner, Stat, StatusBadge } from '../components/ui'

export function MlSpace() {
  const queryClient = useQueryClient()
  const models = useQuery({ queryKey: ['models'], queryFn: predictionApi.models })
  const inference = useQuery({
    queryKey: ['models', 'inference'],
    queryFn: predictionApi.inferenceStatus,
    refetchInterval: 60_000,
  })
  const quality = useQuery({ queryKey: ['quality'], queryFn: () => analyticsApi.quality() })
  const drift = useQuery({ queryKey: ['drift'], queryFn: () => analyticsApi.drift() })
  const alerts = useQuery({ queryKey: ['alerts', false], queryFn: () => analyticsApi.alerts(false) })

  const codes = models.data?.map((model) => model.code) ?? []
  const versions = useQuery({
    queryKey: ['models', 'versions', codes],
    queryFn: async () => {
      const lists = await Promise.all(codes.map((code) => predictionApi.versions(code)))
      return lists.flatMap((list, index) => list.map((version) => ({ ...version, code: codes[index] })))
    },
    enabled: codes.length > 0,
  })

  const promote = useMutation({
    mutationFn: (input: { code: string; version: string }) => predictionApi.promote(input.code, input.version),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['models', 'versions'] }),
  })

  const resolve = useMutation({
    mutationFn: analyticsApi.resolveAlert,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['alerts'] }),
  })

  return (
    <>
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Modèles &amp; qualité</h1>
        <p className="text-sm text-slate-500">
          RMSE, biais, couverture et dérive KS de la fenêtre glissante ; promotion des versions candidates.
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat label="RMSE" value={quality.data?.metrics.rmseMm ?? '—'} unit="mm" />
        <Stat label="Biais" value={quality.data?.metrics.biasMm ?? '—'} unit="mm" />
        <Stat label="Couverture" value={quality.data?.metrics.coveragePct ?? '—'} unit="%" />
        <Stat
          label="Dérive KS (p)"
          value={drift.data?.measure.pValue ?? '—'}
          hint={drift.data?.degraded ? 'dérive significative' : 'distribution stable'}
        />
      </div>

      <Card title="Worker d'inférence (artefacts OLV-3)">
        {inference.isLoading && <Spinner />}
        {inference.error && <ErrorState error={inference.error} />}
        {inference.data && (
          <div className="space-y-3 text-sm">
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
              <span className="text-slate-500">{inference.data.detail}</span>
            </div>
            {inference.data.reachable && (
              <dl className="grid gap-x-6 gap-y-2 sm:grid-cols-2 lg:grid-cols-4">
                <div>
                  <dt className="text-xs uppercase text-slate-500">Modèle servi</dt>
                  <dd className="font-medium text-slate-800">{inference.data.modelName ?? '—'}</dd>
                </div>
                <div>
                  <dt className="text-xs uppercase text-slate-500">Version entraînée</dt>
                  <dd className="font-medium text-slate-800">{inference.data.modelVersion ?? '—'}</dd>
                </div>
                <div>
                  <dt className="text-xs uppercase text-slate-500">Variables d'entrée</dt>
                  <dd className="font-medium text-slate-800">{inference.data.featureCount}</dd>
                </div>
                <div>
                  <dt className="text-xs uppercase text-slate-500">Météo d'entraînement</dt>
                  <dd className="font-medium text-slate-800">{inference.data.weatherSource ?? '—'}</dd>
                </div>
                {inference.data.trainedOn && (
                  <div className="sm:col-span-2">
                    <dt className="text-xs uppercase text-slate-500">Période d'entraînement</dt>
                    <dd className="font-medium text-slate-800">{inference.data.trainedOn}</dd>
                  </div>
                )}
              </dl>
            )}
            {!inference.data.reachable && (
              <p className="text-slate-500">
                Les prévisions retombent sur le bilan FAO-56 local tant que le worker est arrêté.
              </p>
            )}
          </div>
        )}
      </Card>

      <Card title="Catalogue des modèles">
        {(models.isLoading || versions.isLoading) && <Spinner />}
        {models.error && <ErrorState error={models.error} />}
        {versions.error && <ErrorState error={versions.error} />}
        {models.data && models.data.length === 0 && <EmptyState message="Aucun modèle enregistré." />}
        {versions.data && versions.data.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <th className="py-2">Code</th>
                <th className="py-2">Libellé</th>
                <th className="py-2">Famille</th>
                <th className="py-2">Horizon</th>
                <th className="py-2">Version</th>
                <th className="py-2">RMSE saison</th>
                <th className="py-2">Statut</th>
                <th className="py-2" />
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {versions.data.map((version) => {
                const model = models.data?.find((candidate) => candidate.code === version.code)
                return (
                  <tr key={`${version.code}-${version.version}`}>
                    <td className="py-2 font-medium text-slate-800">{version.code}</td>
                    <td className="py-2 text-slate-600">{model?.label ?? '—'}</td>
                    <td className="py-2 text-slate-600">{model?.family ?? '—'}</td>
                    <td className="py-2 text-slate-600">{model ? `${model.horizonDays} j` : '—'}</td>
                    <td className="py-2 text-slate-600">{version.version}</td>
                    <td className="py-2 text-slate-600">
                      {version.seasonalRmseMm != null ? `${version.seasonalRmseMm} mm` : '—'}
                    </td>
                    <td className="py-2">
                      <StatusBadge status={version.status} />
                    </td>
                    <td className="py-2 text-right">
                      {version.status === 'CANDIDATE' && (
                        <button
                          type="button"
                          className="btn-ghost"
                          disabled={promote.isPending}
                          onClick={() => promote.mutate({ code: version.code, version: version.version })}
                        >
                          Promouvoir
                        </button>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        )}
        {models.data && models.data.length > 0 && versions.data && versions.data.length === 0 && (
          <EmptyState message="Aucune version enregistrée pour ces modèles." />
        )}
      </Card>

      <Card title="Alertes de qualité">
        {alerts.isLoading && <Spinner />}
        {alerts.error && <ErrorState error={alerts.error} />}
        {alerts.data && alerts.data.length === 0 && <EmptyState message="Aucune alerte." />}
        {alerts.data && alerts.data.length > 0 && (
          <ul className="divide-y divide-slate-100">
            {alerts.data.map((alert) => (
              <li key={alert.id} className="flex items-center justify-between gap-3 py-3 text-sm">
                <div>
                  <p className="font-medium text-slate-800">
                    {alert.modelCode} · {alert.metric} ({alert.value} / seuil {alert.threshold})
                  </p>
                  <p className="text-slate-500">{alert.message}</p>
                </div>
                {alert.open ? (
                  <button
                    type="button"
                    className="btn-ghost"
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
      </Card>
    </>
  )
}
