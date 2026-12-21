import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { analyticsApi, farmApi, irrigationApi } from '../api/endpoints'
import { Card, EmptyState, ErrorState, Spinner, Stat } from '../components/ui'

export function PlanificateurSpace() {
  const [parcelId, setParcelId] = useState('')
  const farms = useQuery({ queryKey: ['farms'], queryFn: farmApi.list })
  const parcels = useQuery({
    queryKey: ['all-parcels'],
    queryFn: async () => {
      const lists = await Promise.all((farms.data ?? []).map((farm) => farmApi.parcels(farm.id)))
      return lists.flat()
    },
    enabled: !!farms.data && farms.data.length > 0,
  })

  const agro = useQuery({ queryKey: ['agro-indicators'], queryFn: () => analyticsApi.agroIndicators() })

  const balance = useQuery({
    queryKey: ['water-balance', parcelId],
    queryFn: () => irrigationApi.waterBalance(parcelId, 7),
    enabled: !!parcelId,
  })

  const rules = useQuery({ queryKey: ['safety-rules'], queryFn: irrigationApi.safetyRules })

  return (
    <>
      <div>
        <h1 className="text-xl font-semibold text-slate-900">Espace planificateur</h1>
        <p className="text-sm text-slate-500">
          Volumes de campagne, bilan hydrique et règles de sécurité appliquées aux recommandations.
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Stat label="Volume prescrit" value={agro.data?.originalVolumeM3 ?? 0} unit="m³" />
        <Stat label="Volume appliqué" value={agro.data?.appliedVolumeM3 ?? 0} unit="m³" />
        <Stat label="Économie" value={agro.data?.savedVolumeM3 ?? 0} unit="m³" />
        <Stat label="Couverture" value={agro.data?.coveragePct ?? 0} unit="%" />
      </div>

      <Card title="Bilan hydrique d'une parcelle">
        {parcels.isLoading && <Spinner />}
        {parcels.error && <ErrorState error={parcels.error} />}
        {parcels.data && parcels.data.length === 0 && <EmptyState message="Aucune parcelle disponible." />}
        {parcels.data && parcels.data.length > 0 && (
          <div className="space-y-4">
            <div>
              <label className="label" htmlFor="parcel">
                Parcelle
              </label>
              <select
                id="parcel"
                className="input max-w-sm"
                value={parcelId}
                onChange={(e) => setParcelId(e.target.value)}
              >
                <option value="">—</option>
                {parcels.data.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name}
                  </option>
                ))}
              </select>
            </div>

            {balance.isLoading && <Spinner />}
            {balance.error && <ErrorState error={balance.error} />}
            {balance.data && (
              <>
                <dl className="grid grid-cols-2 gap-4 sm:grid-cols-4">
                  <div>
                    <dt className="text-xs uppercase text-slate-500">Déficit Dr</dt>
                    <dd className="text-lg font-semibold">{balance.data.deficitDrMm.toFixed(1)} mm</dd>
                  </div>
                  <div>
                    <dt className="text-xs uppercase text-slate-500">ETc cumulée</dt>
                    <dd className="text-lg font-semibold">{balance.data.etcSumMm.toFixed(1)} mm</dd>
                  </div>
                  <div>
                    <dt className="text-xs uppercase text-slate-500">Pluie efficace</dt>
                    <dd className="text-lg font-semibold">{balance.data.rainPeMm.toFixed(1)} mm</dd>
                  </div>
                  <div>
                    <dt className="text-xs uppercase text-slate-500">Dose cible</dt>
                    <dd className="text-lg font-semibold text-olive-700">{balance.data.targetMm.toFixed(1)} mm</dd>
                  </div>
                </dl>

                {balance.data.dailyDeficitMm.length > 0 && (
                  <div>
                    <p className="mb-2 text-xs uppercase text-slate-500">Déficit journalier vs D* ({balance.data.dStarMm} mm)</p>
                    <div className="flex h-24 items-end gap-1">
                      {balance.data.dailyDeficitMm.map((value, index) => {
                        const peak = Math.max(balance.data!.dStarMm, ...balance.data!.dailyDeficitMm, 1)
                        return (
                          <div
                            key={index}
                            className={`flex-1 rounded-t ${value >= balance.data!.dStarMm ? 'bg-rose-400' : 'bg-olive-400'}`}
                            style={{ height: `${Math.max(4, (value / peak) * 100)}%` }}
                            title={`${value.toFixed(1)} mm`}
                          />
                        )
                      })}
                    </div>
                  </div>
                )}
              </>
            )}
          </div>
        )}
      </Card>

      <Card title={`Campagne ${agro.data?.campaignYear ?? new Date().getFullYear()}`}>
        {agro.isLoading && <Spinner />}
        {agro.error && <ErrorState error={agro.error} />}
        {agro.data && (
          <ul className="space-y-2 text-sm text-slate-700">
            <li>Irrigations enregistrées : {agro.data.irrigationsCount}</li>
            <li>Dose moyenne appliquée : {agro.data.avgDoseMm} mm</li>
            <li>Déficit de consigne : {agro.data.coveragePct} %</li>
          </ul>
        )}
      </Card>

      <Card title="Règles de sécurité">
        {rules.isLoading && <Spinner />}
        {rules.error && <ErrorState error={rules.error} />}
        {rules.data && rules.data.length === 0 && <EmptyState message="Aucune règle paramétrée." />}
        {rules.data && rules.data.length > 0 && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <th className="py-2">Règle</th>
                <th className="py-2">Horizon</th>
                <th className="py-2">Valeur</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {rules.data.map((rule) => (
                <tr key={rule.id}>
                  <td className="py-2 font-medium text-slate-800">{rule.code}</td>
                  <td className="py-2 text-slate-600">{rule.horizonDays} j</td>
                  <td className="py-2 text-slate-600">{rule.value}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
    </>
  )
}
