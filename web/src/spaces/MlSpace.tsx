import { useQuery } from '@tanstack/react-query'
import { irrigationApi } from '../api/endpoints'
import { Card, ErrorState, Field, Notice, Spinner, Stat } from '../components/ui'

/**
 * Le worker OLV-3 est desormais le seul fournisseur de dose.
 * Cet ecran expose son etat vu par irrigation-service (et non plus par
 * prediction/analytics-service, retires du MVP).
 */
export function MlSpace() {
  const status = useQuery({
    queryKey: ['model-status'],
    queryFn: irrigationApi.modelStatus,
    refetchInterval: 30_000,
  })
  const rules = useQuery({ queryKey: ['safety-rules'], queryFn: irrigationApi.safetyRules })

  return (
    <>
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Moteur de recommandation</h1>
        <p className="text-sm text-slate-500">
          Etat du worker d&apos;inference OLV-3 et des garde-fous appliques a chaque dose.
        </p>
      </div>

      {status.isLoading && <Spinner />}
      {status.error && <ErrorState error={status.error} />}

      {status.data && (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Stat
              label="Worker ML"
              value={status.data.workerReachable ? 'joignable' : 'indisponible'}
              tone={status.data.workerReachable ? 'positive' : 'danger'}
              hint={status.data.detail}
            />
            <Stat
              label="Version du modele"
              value={status.data.modelVersion ?? '—'}
              hint="artefact servi par le worker"
            />
            <Stat
              label="Variables d'entree"
              value={status.data.featureCount || '—'}
              unit={status.data.featureCount ? 'features' : undefined}
              hint="projection Java identique a Python"
            />
            <Stat
              label="Moteur actif"
              value={status.data.activeSource === 'ML' ? 'ML' : 'FAO-56'}
              tone={status.data.activeSource === 'ML' ? 'positive' : 'warning'}
              hint={
                status.data.activeSource === 'ML'
                  ? 'dose produite par le modele'
                  : 'repli local, worker inactif'
              }
            />
          </div>

          {!status.data.workerReachable && (
            <Notice tone="warning" title="Mode degrade">
              Le worker d&apos;inference ne repond pas. Les nouvelles recommandations utilisent le
              bilan FAO-56 local et sont marquees <code>FAO_FALLBACK</code> dans l&apos;historique.
              Demarrez le conteneur <code>ml-inference-service</code> pour retrouver le mode ML.
            </Notice>
          )}

          <Card title="Garde-fous appliques cote worker">
            {rules.isLoading && <Spinner />}
            {rules.error && <ErrorState error={rules.error} />}
            {rules.data && rules.data.length === 0 && (
              <p className="text-sm text-slate-500">Aucune regle exposee.</p>
            )}
            {rules.data && rules.data.length > 0 && (
              <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {rules.data.map((rule) => (
                  <Field
                    key={rule.id}
                    label={`${rule.code} (${rule.horizonDays} j)`}
                    value={String(rule.value)}
                  />
                ))}
              </dl>
            )}
          </Card>
        </>
      )}
    </>
  )
}