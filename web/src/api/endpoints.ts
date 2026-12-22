import { request } from './client'
import type {
  AgroIndicators,
  AlertView,
  ApplicationRequest,
  Calibration,
  Canal,
  CoveragePoint,
  DecisionHumaine,
  Drift,
  Et0Result,
  Farm,
  FarmRequest,
  IrrigationApplication,
  InferenceStatus,
  Model,
  ModelVersion,
  NotificationAlert,
  NotificationSend,
  Parcel,
  ParcelFreshness,
  ParcelRequest,
  ParcelSchedule,
  Prediction,
  ProfilRequest,
  ProfilView,
  Quality,
  QualityAlert,
  Recommendation,
  RecommendationStatus,
  RecommendationTrace,
  Role,
  SafetyRule,
  SensorReading,
  SensorView,
  Session,
  Subscription,
  TokenResponse,
  UserView,
  WaterBalance,
  WeatherObservation,
} from './types'

export interface LoginPayload {
  email: string
  password: string
}

export interface RegisterPayload extends LoginPayload {
  fullName: string
  roles: Role[]
}

const query = (params: Record<string, string | number | boolean | undefined | null>): string => {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value))
    }
  })
  const serialized = search.toString()
  return serialized ? `?${serialized}` : ''
}

export const authApi = {
  login: (body: LoginPayload) =>
    request<TokenResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify(body),
      anonymous: true,
    }),
  register: (body: RegisterPayload) =>
    request<TokenResponse>('/api/v1/auth/register', {
      method: 'POST',
      body: JSON.stringify(body),
      anonymous: true,
    }),
  refresh: (refreshToken: string) =>
    request<TokenResponse>('/api/v1/auth/refresh', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
      anonymous: true,
    }),
  user: (id: string) => request<UserView>(`/api/v1/auth/users/${id}`),
  changeRoles: (id: string, roles: Role[]) =>
    request<UserView>(`/api/v1/auth/users/${id}/roles`, {
      method: 'POST',
      body: JSON.stringify({ roles }),
    }),
}

export const farmApi = {
  list: () => request<Farm[]>('/api/v1/farms'),
  find: (id: string) => request<Farm>(`/api/v1/farms/${id}`),
  create: (body: FarmRequest) =>
    request<Farm>('/api/v1/farms', { method: 'POST', body: JSON.stringify(body) }),
  parcels: (farmId: string) => request<Parcel[]>(`/api/v1/parcels${query({ farmId })}`),
  parcel: (parcelId: string) => request<Parcel>(`/api/v1/parcels/${parcelId}`),
  createParcel: (farmId: string, body: ParcelRequest) =>
    request<Parcel>(`/api/v1/parcels${query({ farmId })}`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  updateParcel: (parcelId: string, body: ParcelRequest) =>
    request<Parcel>(`/api/v1/parcels/${parcelId}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),
  archiveParcel: (parcelId: string) =>
    request<void>(`/api/v1/parcels/${parcelId}`, { method: 'DELETE' }),
  agroProfile: (parcelId: string) =>
    request<ProfilView>(`/api/v1/parcels/${parcelId}/agro-profile`),
  saveAgroProfile: (parcelId: string, body: ProfilRequest) =>
    request<ProfilView>(`/api/v1/parcels/${parcelId}/agro-profile`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),
}

export const irrigationApi = {
  recommend: (parcelId: string, horizonDays = 7) =>
    request<Recommendation>('/api/v1/irrigation/recommendations', {
      method: 'POST',
      body: JSON.stringify({ parcelId, horizonDays }),
    }),
  list: (parcelId?: string, status?: RecommendationStatus) =>
    request<Recommendation[]>(
      `/api/v1/irrigation/recommendations${query({ parcelId, status })}`,
    ),
  find: (id: string) => request<Recommendation>(`/api/v1/irrigation/recommendations/${id}`),
  trace: (id: string) =>
    request<RecommendationTrace>(`/api/v1/irrigation/recommendations/${id}/trace`),
  decide: (id: string, decision: DecisionHumaine, doseMm?: number, commentaire?: string) =>
    request<Recommendation>(`/api/v1/irrigation/recommendations/${id}/decision`, {
      method: 'POST',
      body: JSON.stringify({ decision, doseMm, commentaire }),
    }),
  applications: (parcelId?: string) =>
    request<IrrigationApplication[]>(`/api/v1/irrigation/applications${query({ parcelId })}`),
  declareApplication: (body: ApplicationRequest) =>
    request<IrrigationApplication>('/api/v1/irrigation/applications', {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  waterBalance: (parcelId: string, windowDays?: number) =>
    request<WaterBalance>(
      `/api/v1/irrigation/parcels/${parcelId}/water-balance${query({ windowDays })}`,
    ),
  safetyRules: () => request<SafetyRule[]>('/api/v1/irrigation/safety-rules'),
  schedule: (parcelIds: string[], windowDays = 7) => {
    const params = parcelIds.map((id) => `parcelIds=${encodeURIComponent(id)}`)
    params.push(`windowDays=${windowDays}`)
    return request<ParcelSchedule[]>(`/api/v1/irrigation/schedule?${params.join('&')}`)
  },
}

export const predictionApi = {
  predict: (parcelId: string, horizonDays = 7) =>
    request<Prediction>('/api/v1/predictions', {
      method: 'POST',
      body: JSON.stringify({ parcelId, horizonDays }),
    }),
  predictions: (parcelId?: string) =>
    request<Prediction[]>(`/api/v1/predictions${query({ parcelId })}`),
  models: () => request<Model[]>('/api/v1/models'),
  inferenceStatus: () => request<InferenceStatus>('/api/v1/models/inference'),
  versions: (code: string) => request<ModelVersion[]>(`/api/v1/models/${code}/versions`),
  promote: (code: string, version: string) =>
    request<ModelVersion>(`/api/v1/models/${code}/versions/${version}/promote`, {
      method: 'POST',
    }),
  archive: (code: string, version: string) =>
    request<ModelVersion>(`/api/v1/models/${code}/versions/${version}/archive`, {
      method: 'POST',
    }),
  calibrations: (modelCode?: string) =>
    request<Calibration[]>(`/api/v1/calibrations${query({ modelCode })}`),
}

export const analyticsApi = {
  quality: (modelCode?: string) =>
    request<Quality>(`/api/v1/analytics/quality${query({ modelCode })}`),
  coverage: (modelCode?: string) =>
    request<CoveragePoint[]>(`/api/v1/analytics/coverage/timeseries${query({ modelCode })}`),
  drift: (modelCode?: string) => request<Drift>(`/api/v1/analytics/drift${query({ modelCode })}`),
  alerts: (onlyOpen = false) =>
    request<QualityAlert[]>(`/api/v1/analytics/alerts${query({ onlyOpen })}`),
  resolveAlert: (id: string) =>
    request<QualityAlert>(`/api/v1/analytics/alerts/${id}/resolve`, { method: 'POST' }),
  evaluate: (modelCode: string, modelVersion?: string) =>
    request<QualityAlert[]>(`/api/v1/analytics/evaluate${query({ modelCode, modelVersion })}`, {
      method: 'POST',
    }),
  agroIndicators: (campaignYear?: number) =>
    request<AgroIndicators>(`/api/v1/analytics/agro-indicators${query({ campaignYear })}`),
}

export const notificationApi = {
  subscriptions: () => request<Subscription[]>('/api/v1/notifications/subscriptions'),
  subscribe: (body: { type: string; canal: Canal; adresse: string }) =>
    request<Subscription>('/api/v1/notifications/subscriptions', {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  unsubscribe: (id: string) =>
    request<Subscription>(`/api/v1/notifications/subscriptions/${id}`, { method: 'DELETE' }),
  alerts: (onlyPending = false) =>
    request<NotificationAlert[]>(`/api/v1/notifications${query({ onlyPending })}`),
  sends: (alertId: string) =>
    request<NotificationSend[]>(`/api/v1/notifications/${alertId}/sends`),
}

export const alertApi = {
  list: (params: { parcelId?: string; status?: string; severity?: string } = {}) =>
    request<AlertView[]>(`/api/v1/alerts${query(params)}`),
  acknowledge: (id: string) => request<AlertView>(`/api/v1/alerts/${id}/acknowledge`, { method: 'POST' }),
}

export const sensorApi = {
  list: (parcelId: string) => request<SensorView[]>(`/api/v1/sensors${query({ parcelId })}`),
  readings: (sensorId: string, from?: string, to?: string) =>
    request<SensorReading[]>(`/api/v1/sensors/${sensorId}/readings${query({ from, to })}`),
  freshness: (parcelId: string) =>
    request<ParcelFreshness>(`/api/v1/sensors/parcels/${parcelId}/freshness`),
  register: (body: { parcelId: string; serial: string; type: string; depthCm: number }) =>
    request<SensorView>('/api/v1/sensors', { method: 'POST', body: JSON.stringify(body) }),
  ingest: (
    sensorId: string,
    body: { measuredAt: string; humidityPct: number; temperatureC?: number | null },
  ) =>
    request<SensorReading>(`/api/v1/sensors/${sensorId}/readings`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
}

export const weatherApi = {
  et0: (params: { stationId: string; lat: number; lon: number; elevation: number; from?: string; to?: string }) =>
    request<Et0Result[]>(`/api/v1/weather/et0${query(params)}`),
  observations: (params: { stationId: string; from?: string; to?: string }) =>
    request<WeatherObservation[]>(`/api/v1/weather/observations${query(params)}`),
}

export type { Session }
