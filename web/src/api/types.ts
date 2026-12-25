/** Contrats REST alignés sur les DTO des microservices OliveSmart. */

export type Role = 'EXPLOITANT' | 'AGRONOME' | 'PLANIFICATEUR' | 'ML_ENGINEER' | 'ADMIN' | 'SERVICE'

export const ROLES: Role[] = ['EXPLOITANT', 'AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN', 'SERVICE']

/** Libellés lisibles, pour les en-têtes et les écrans d'administration. */
export const ROLE_LABELS: Record<Role, string> = {
  EXPLOITANT: 'Exploitant',
  AGRONOME: 'Agronome',
  PLANIFICATEUR: 'Planificateur',
  ML_ENGINEER: 'Ingénieur ML',
  ADMIN: 'Administrateur',
  SERVICE: 'Service',
}

/**
 * Un compte ADMIN cumule souvent EXPLOITANT (rôle attribué à l'amorçage) tout en
 * accédant à tous les espaces. On affiche donc « Administrateur (tous les espaces) »
 * plutôt que la liste brute des rôles, qui laisse croire à une erreur d'attribution.
 */
export function describeRoles(roles: Role[]): string {
  if (roles.includes('ADMIN')) {
    return 'Administrateur (tous les espaces)'
  }
  const labels = roles.filter((role) => role !== 'SERVICE').map((role) => ROLE_LABELS[role])
  return labels.length > 0 ? labels.join(' · ') : 'Aucun rôle'
}

export interface Session {
  accessToken: string
  refreshToken: string
  userId: string
  email: string
  fullName: string
  roles: Role[]
}

// --- auth-service --------------------------------------------------------

export interface UserView {
  id: string
  email: string
  fullName: string
  roles: Role[]
  enabled: boolean
}

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresInSeconds: number
  user: UserView
}

// --- farm-service --------------------------------------------------------

export interface Farm {
  id: string
  name: string
  ownerId: string
  region: string | null
  createdAt: string
}

export interface FarmRequest {
  name: string
  region?: string | null
  ownerId?: string | null
}

export type ParcelStatus = 'ACTIVE' | 'FALLOW' | 'ARCHIVED'

export type SoilTexture =
  | 'SABLEUSE'
  | 'LIMONEUSE'
  | 'LIMONO_SABLEUSE'
  | 'ARGILO_LIMONEUSE'
  | 'ARGILEUSE'

export const SOIL_TEXTURES: { value: SoilTexture; label: string }[] = [
  { value: 'SABLEUSE', label: 'Sableuse' },
  { value: 'LIMONEUSE', label: 'Limoneuse' },
  { value: 'LIMONO_SABLEUSE', label: 'Limon sableuse' },
  { value: 'ARGILO_LIMONEUSE', label: 'Argilo-limoneuse' },
  { value: 'ARGILEUSE', label: 'Argileuse' },
]

export interface ProfilRequest {
  soilTexture: SoilTexture
  /** Réserve utile totale, bornée 65–110 mm par le service. */
  tawMm: number
  /** Profondeur racinaire en mm, strictement positive et obligatoire. */
  rootDepthMm: number
  /** Coefficient cultural, borné 0,05–1,3. */
  kc: number
  canopyIndex?: number | null
  dStarMm?: number | null
  /** Efficacité du système d'irrigation, 0,9 par défaut. */
  eta?: number | null
}

export interface ProfilView {
  id: string
  tawMm: number
  rawMm: number
  rootDepthMm: number | null
  soilTexture: SoilTexture
  kc: number
  canopyIndex: number | null
  dStarMm: number
  eta: number
  updatedAt: string
}

export interface ParcelRequest {
  name: string
  areaHa: number
  variety?: string | null
  latitude?: number | null
  longitude?: number | null
  altitudeM?: number | null
  boundaryWkt?: string | null
  ownerId?: string | null
  profile?: ProfilRequest | null
}

export interface Parcel {
  id: string
  farmId: string
  ownerId: string | null
  name: string
  areaHa: number
  variety: string | null
  latitude: number | null
  longitude: number | null
  altitudeM: number | null
  boundaryWkt: string | null
  weatherZoneId: string | null
  status: ParcelStatus
  profile: ProfilView | null
  createdAt: string
  updatedAt: string
}

// --- irrigation-service --------------------------------------------------

export type RecommendationStatus =
  | 'GENEREE'
  | 'BLOQUEE'
  | 'EN_ATTENTE_VALIDATION'
  | 'VALIDEE'
  | 'MODIFIEE'
  | 'REJETEE'
  | 'EXPIREE'
  | 'APPLIQUEE'

export type ModeCalcul = 'NOMINAL' | 'DEGRADE_FAO_SONDE'

export type DecisionHumaine = 'VALIDEE' | 'MODIFIEE' | 'REJETEE'

export type ResultatRegle = 'PASSEE' | 'BLOQUANTE' | 'AJUSTEE'

export interface Recommendation {
  id: string
  parcelId: string
  horizonDays: number
  status: RecommendationStatus
  doseMm: number
  validatedDoseMm: number | null
  intervalLowMm: number
  intervalHighMm: number
  modelCode: string | null
  modelVersion: string | null
  computationMode: ModeCalcul | null
  nominalLevel: boolean
  blockReason: string | null
  agronomistId: string | null
  decisionComment: string | null
  decidedAt: string | null
  generatedAt: string
  predictionSource: 'ML' | 'FAO_FALLBACK'
  fallbackReason: string | null
  inputMeasuredAt: string | null
}

export interface DecisionSecurite {
  rule: string
  outcome: ResultatRegle
  detail: string | null
}

export interface RecommendationTrace {
  recommendation: Recommendation
  inputs: string[]
  appliedRules: string[]
  securityDecisions: DecisionSecurite[]
}

export interface WaterBalance {
  parcelId: string
  from: string | null
  to: string | null
  deficitDrMm: number
  rainPeMm: number
  etcSumMm: number
  dStarMm: number
  eta: number
  targetMm: number
  /** Déficit journalier sur la fenêtre demandée. */
  dailyDeficitMm: number[]
}

export interface ParcelSchedule {
  parcelId: string
  parcelName: string | null
  horizonDays: number
  status: string | null
  doseMm: number
  intervalLowMm: number
  intervalHighMm: number
  deficitDrMm: number | null
  dStarMm: number | null
  targetMm: number | null
  stressRatio: number | null
  sensorStale: boolean
  modelCode: string | null
}

export interface IrrigationApplication {
  id: string
  parcelId: string
  recommendationId: string | null
  startedAt: string
  durationMin: number
  mmEquivalent: number
}

export interface ApplicationRequest {
  recommendationId?: string | null
  parcelId: string
  startedAt: string
  durationMin: number
  mmEquivalent: number
  /** Debit du systeme d'irrigation en m3/h ; le back-end recalcule mmEquivalent depuis cette valeur. */
  flowM3h: number
}

export interface SafetyRule {
  id: string
  code: string
  horizonDays: number
  value: number
}

// --- farm-service : mesures terrain et previsions -------------------------
// Absorbe les anciens services sensor / weather / forecast.

export type MeasureSource = 'OBSERVED' | 'ESTIMATED' | 'MANUAL'

export interface SensorView {
  id: string
  parcelId: string
  serial: string
  type: string
  depthCm: number
  installedAt: string
  active: boolean
}

export interface SensorReading {
  id: number
  sensorId: string
  parcelId: string
  measuredAt: string
  humidityPct: number
  temperatureC: number | null
}

export interface SensorFreshness {
  sensorId: string
  serial: string | null
  humidityPct: number | null
  measuredAt: string | null
  ageHours: number | null
  stale: boolean
}

export interface ParcelFreshness {
  parcelId: string
  sensors: SensorFreshness[]
  mostRecentAgeHours: number | null
  anyStale: boolean
}

export interface WeatherObservationView {
  id: number | null
  parcelId: string
  stationId: string
  day: string
  tmeanC: number | null
  tmaxC: number | null
  tminC: number | null
  humidityPct: number | null
  windMs: number | null
  solarMj: number | null
  rainfallMm: number
  et0Mm: number | null
  source: MeasureSource
}

export interface WeatherObservationRequest {
  day: string
  tmaxC?: number | null
  tminC?: number | null
  humidityPct?: number | null
  windMs?: number | null
  solarMj?: number | null
  rainfallMm: number
  et0Mm?: number | null
}

export interface ForecastDay {
  day: string
  tminC: number
  tmaxC: number
  humidityPct: number
  windMs: number
  solarMj: number
  rainMm: number
  et0Mm: number
}

export interface ForecastView {
  parcelId: string
  from: string
  to: string
  horizonDays: number
  rainSumMm: number
  et0SumMm: number
  source: MeasureSource
  days: ForecastDay[]
}

export interface ModelStatus {
  workerReachable: boolean
  modelVersion: string | null
  featureCount: number
  activeSource: 'ML' | 'FAO_FALLBACK'
  detail: string
}