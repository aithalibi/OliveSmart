import type { ReactNode } from 'react'

export interface ChartPoint {
  label: string
  value: number
  /** Borne basse de l'intervalle de confiance (bande). */
  low?: number
  /** Borne haute de l'intervalle de confiance (bande). */
  high?: number
}

export interface BandChartProps {
  points: ChartPoint[]
  unit?: string
  height?: number
  /** Seuil horizontal affiché en pointillés (D*, plafond…). */
  threshold?: { value: number; label: string }
  color?: string
  ariaLabel?: string
}

/** Courbe avec bande d'incertitude (intervalle conformal OLV-3). */
export function BandChart({
  points,
  unit = 'mm',
  height = 190,
  threshold,
  color = '#6d7c2c',
  ariaLabel,
}: BandChartProps) {
  if (points.length === 0) {
    return <p className="py-8 text-center text-sm text-slate-500">Aucune donnée à afficher.</p>
  }

  const width = 640
  const padding = { top: 12, right: 14, bottom: 26, left: 40 }
  const plotWidth = width - padding.left - padding.right
  const plotHeight = height - padding.top - padding.bottom

  const candidates = points.flatMap((p) => [p.value, p.low ?? p.value, p.high ?? p.value])
  if (threshold) candidates.push(threshold.value)
  const rawMin = Math.min(...candidates)
  const rawMax = Math.max(...candidates)
  const span = rawMax - rawMin || Math.max(1, Math.abs(rawMax) || 1)
  const min = rawMin - span * 0.12
  const max = rawMax + span * 0.12

  const x = (index: number) =>
    padding.left + (points.length === 1 ? plotWidth / 2 : (index / (points.length - 1)) * plotWidth)
  const y = (value: number) =>
    padding.top + plotHeight - ((value - min) / (max - min)) * plotHeight

  const line = points.map((p, i) => `${i === 0 ? 'M' : 'L'}${x(i).toFixed(1)},${y(p.value).toFixed(1)}`).join(' ')

  const hasBand = points.some((p) => p.low != null && p.high != null)
  let band = ''
  if (hasBand) {
    const top = points.map((p, i) => `${i === 0 ? 'M' : 'L'}${x(i).toFixed(1)},${y(p.high ?? p.value).toFixed(1)}`)
    const bottom = points
      .slice()
      .reverse()
      .map((p, i) => `L${x(points.length - 1 - i).toFixed(1)},${y(p.low ?? p.value).toFixed(1)}`)
    band = `${top.join(' ')} ${bottom.join(' ')} Z`
  }

  const ticks = [min, min + (max - min) / 2, max]

  return (
    <figure className="w-full">
      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="h-auto w-full"
        role="img"
        aria-label={ariaLabel ?? 'Évolution de la dose recommandée'}
      >
        {ticks.map((tick) => (
          <g key={tick}>
            <line
              x1={padding.left}
              x2={width - padding.right}
              y1={y(tick)}
              y2={y(tick)}
              stroke="#e2e8f0"
              strokeWidth="1"
            />
            <text x={padding.left - 6} y={y(tick) + 4} textAnchor="end" fontSize="10" fill="#94a3b8">
              {tick.toFixed(0)}
            </text>
          </g>
        ))}

        {threshold && (
          <g>
            <line
              x1={padding.left}
              x2={width - padding.right}
              y1={y(threshold.value)}
              y2={y(threshold.value)}
              stroke="#e11d48"
              strokeWidth="1.5"
              strokeDasharray="5 4"
            />
            <text x={width - padding.right} y={y(threshold.value) - 4} textAnchor="end" fontSize="10" fill="#e11d48">
              {threshold.label}
            </text>
          </g>
        )}

        {hasBand && <path d={band} fill={color} fillOpacity="0.14" />}
        <path d={line} fill="none" stroke={color} strokeWidth="2.2" strokeLinejoin="round" strokeLinecap="round" />

        {points.map((p, i) => (
          <g key={`${p.label}-${i}`}>
            <circle cx={x(i)} cy={y(p.value)} r="3" fill="#fff" stroke={color} strokeWidth="2">
              <title>{`${p.label} : ${p.value.toFixed(1)} ${unit}`}</title>
            </circle>
            {(points.length <= 12 || i % 2 === 0) && (
              <text x={x(i)} y={height - 8} textAnchor="middle" fontSize="10" fill="#94a3b8">
                {p.label}
              </text>
            )}
          </g>
        ))}
      </svg>
      <figcaption className="mt-1 flex flex-wrap items-center gap-3 text-xs text-slate-500">
        <span className="inline-flex items-center gap-1">
          <span className="inline-block h-0.5 w-4" style={{ backgroundColor: color }} /> valeur
        </span>
        {hasBand && (
          <span className="inline-flex items-center gap-1">
            <span className="inline-block h-2 w-4 rounded-sm" style={{ backgroundColor: color, opacity: 0.18 }} />{' '}
            intervalle
          </span>
        )}
        <span>en {unit}</span>
      </figcaption>
    </figure>
  )
}

/** Histogramme compact (déficit journalier, ET0 quotidienne…). */
export function BarChart({
  points,
  unit = 'mm',
  height = 130,
  threshold,
}: {
  points: ChartPoint[]
  unit?: string
  height?: number
  threshold?: number
}) {
  if (points.length === 0) return <p className="py-6 text-center text-sm text-slate-500">Aucune donnée.</p>
  const peak = Math.max(threshold ?? 0, ...points.map((p) => p.value), 1)
  return (
    <figure className="w-full">
      <div className="flex items-end gap-1" style={{ height }}>
        {points.map((p, index) => {
          const over = threshold != null && p.value >= threshold
          return (
            <div
              key={`${p.label}-${index}`}
              className={`flex-1 rounded-t transition ${over ? 'bg-rose-400' : 'bg-olive-400'}`}
              style={{ height: `${Math.max(3, (p.value / peak) * 100)}%` }}
              title={`${p.label} : ${p.value.toFixed(1)} ${unit}`}
            />
          )
        })}
      </div>
      <figcaption className="mt-2 flex items-center justify-between text-xs text-slate-500">
        <span>{points[0]?.label}</span>
        {threshold != null && (
          <span className="text-rose-600">
            seuil {threshold} {unit}
          </span>
        )}
        <span>{points[points.length - 1]?.label}</span>
      </figcaption>
    </figure>
  )
}

export interface SparklineProps {
  values: number[]
  color?: string
  height?: number
}

export function Sparkline({ values, color = '#8b9c3c', height = 34 }: SparklineProps) {
  if (values.length < 2) return null
  const min = Math.min(...values)
  const max = Math.max(...values)
  const span = max - min || 1
  const d = values
    .map((v, i) => `${i === 0 ? 'M' : 'L'}${(i / (values.length - 1)) * 100},${28 - ((v - min) / span) * 24}`)
    .join(' ')
  return (
    <svg viewBox="0 0 100 32" preserveAspectRatio="none" className="w-full" style={{ height }} aria-hidden="true">
      <path d={d} fill="none" stroke={color} strokeWidth="2" vectorEffect="non-scaling-stroke" />
    </svg>
  )
}

/** Jauge horizontale avec repère de seuil. */
export function Gauge({
  value,
  max,
  threshold,
  unit = 'mm',
  label,
}: {
  value: number
  max: number
  threshold?: number
  unit?: string
  label?: ReactNode
}) {
  const ratio = Math.min(1, Math.max(0, max === 0 ? 0 : value / max))
  const thresholdRatio = threshold == null ? null : Math.min(1, Math.max(0, threshold / max))
  return (
    <div>
      {label && <p className="mb-1 text-xs text-slate-500">{label}</p>}
      <div className="relative h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
        <div className="h-full rounded-full bg-olive-500" style={{ width: `${ratio * 100}%` }} />
        {thresholdRatio != null && (
          <span
            className="absolute top-0 h-full w-0.5 bg-rose-500"
            style={{ left: `${thresholdRatio * 100}%` }}
            title={`seuil ${threshold} ${unit}`}
          />
        )}
      </div>
      <p className="mt-1 text-xs text-slate-500">
        {value.toFixed(1)} / {max.toFixed(1)} {unit}
      </p>
    </div>
  )
}
