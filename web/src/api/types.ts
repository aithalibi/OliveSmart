/** Contrats REST alignés sur les DTO des microservices OliveSmart. */

export type Role = 'EXPLOITANT' | 'AGRONOME' | 'PLANIFICATEUR' | 'ML_ENGINEER' | 'ADMIN' | 'SERVICE'

export const ROLES: Role[] = ['EXPLOITANT', 'AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN', 'SERVICE']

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
  security: DecisionSecurite[]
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

// --- prediction-service --------------------------------------------------

export interface Prediction {
  id: string
  parcelId: string
  modelCode: string
  modelVersion: string | null
  horizonDays: number
  doseMm: number
  lowMm: number
  highMm: number
  intervalWidthMm: number
  strategy: string | null
  lowerBound: boolean
  degraded: boolean
  inputFingerprint: string | null
  createdAt: string
}

export interface Model {
  id: string
  code: string
  label: string
  horizonDays: number
  family: string
  description: string | null
}

export type VersionStatus = 'CANDIDATE' | 'PROMUE' | 'ARCHIVEE'

export interface InferenceStatus {
  enabled: boolean
  reachable: boolean
  modelVersion: string | null
  modelName: string | null
  featureCount: number
  weatherSource: string | null
  trainedOn: string | null
  rmseSeasonalMm: number | null
  detail: string
}

export interface ModelVersion {
  id: string
  version: string
  mlflowRunId: string | null
  simulationSeed: number | null
  trainingSeed: number | null
  seasonalRmseMm: number | null
  seasonalCoveragePct: number | null
  status: VersionStatus
  createdAt: string
  promotedAt: string | null
}

export interface Calibration {
  id: string
  modelCode: string
  version: string
  strategy: string
  level: number
  quantileMm: number
  windowStart: string
  windowEnd: string
  residualCount: number
}

// --- analytics-service ---------------------------------------------------

export interface QualityMetrics {
  rmseMm: number
  maeMm: number
  biasMm: number
  coveragePct: number
  meanWidthMm: number
  sampleSize: number
}

export interface Quality {
  modelCode: string | null
  from: string | null
  to: string | null
  metrics: QualityMetrics
  withinThresholds: boolean
  breaches: string[]
}

export interface CoveragePoint {
  day: string
  coveragePct: number
  widthMm: number
  sampleSize: number
}

export interface Drift {
  modelCode: string | null
  from: string | null
  to: string | null
  measure: { statistic: number; pValue: number; sampleSize: number; significant: boolean }
  degraded: boolean
}

export interface QualityAlert {
  id: string
  modelCode: string
  modelVersion: string | null
  metric: string
  value: number
  threshold: number
  message: string
  raisedAt: string
  resolvedAt: string | null
  open: boolean
}

export interface AgroIndicators {
  campaignYear: number
  originalVolumeM3: number
  appliedVolumeM3: number
  savedVolumeM3: number
  irrigationsCount: number
  avgDoseMm: number
  coveragePct: number
}

// --- notification-service ------------------------------------------------

export type Canal = 'EMAIL' | 'SMS' | 'WHATSAPP'

export const CANAUX: Canal[] = ['EMAIL', 'SMS', 'WHATSAPP']

export interface Subscription {
  id: string
  userId: string
  type: string
  canal: Canal
  adresse: string
  actif: boolean
  createdAt: string
}

export interface NotificationAlert {
  id: string
  type: string
  parcelId: string | null
  severity: string
  title: string
  message: string
  createdAt: string
  processedAt: string | null
  sentCount: number
  failedCount: number
}

export type SendStatus = 'EN_ATTENTE' | 'ENVOYE' | 'ECHEC' | 'ABANDONNE'

// --- alert-service -------------------------------------------------------

export type AlertStatus = 'OUVERTE' | 'ACQUITTEE' | 'RESOLUE'
export type Severity = 'INFO' | 'AVERTISSEMENT' | 'CRITIQUE'

export interface AlertView {
  id: string
  parcelId: string | null
  severity: Severity
  code: string
  message: string
  status: AlertStatus
  raisedAt: string
  acknowledgedAt: string | null
  acknowledgedBy: string | null
}

// --- sensor-service ------------------------------------------------------

export type SensorType = 'CAPACITIVE' | 'TENSIOMETRIQUE' | 'RESISTIVE'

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
  measuredAt: string
  humidityPct: number
  temperatureC: number | null
}

export interface SensorFreshness {
  sensorId: string
  serial: string | null
  lastMeasuredAt: string | null
  stale: boolean
  ageHours: number
  humidityPct: number | null
  temperatureC: number | null
}

export interface ParcelFreshness {
  parcelId: string
  sensors: SensorFreshness[]
  mostRecentAgeHours: number
  anyStale: boolean
}

// --- weather-service -----------------------------------------------------

export interface Et0Result {
  id?: number | null
  stationId: string
  day: string
  et0Mm: number
  source?: string | null
  [key: string]: unknown
}

export interface WeatherObservation {
  id: number | null
  stationId: string
  day: string
  tmeanC: number
  tmaxC: number
  tminC: number
  humidityPct: number
  windMs: number
  solarMj: number
  rainfallMm: number
  lat: number
  lon: number
  elevationM: number
  createdAt: string | null
}


export interface NotificationSend {
  id: string
  channel: Canal
  recipient: string
  subject: string | null
  status: SendStatus
  attempts: number
  error: string | null
  sentAt: string | null
}
