import { request } from './client'
import type {
  ApplicationRequest,
  DecisionHumaine,
  Farm,
  FarmRequest,
  ForecastView,
  IrrigationApplication,
  ModelStatus,
  Parcel,
  ParcelFreshness,
  ParcelRequest,
  ParcelSchedule,
  ProfilRequest,
  ProfilView,
  Recommendation,
  RecommendationStatus,
  RecommendationTrace,
  Role,
  SafetyRule,
  SensorReading,
  SensorView,
  Session,
  TokenResponse,
  UserView,
  WaterBalance,
  WeatherObservationRequest,
  WeatherObservationView,
} from './types'

export interface LoginPayload {
  email: string
  password: string
}

export interface RegisterPayload extends LoginPayload {
  fullName: string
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
  // L'auto-inscription n'attribue que le role EXPLOITANT : les autres roles
  // passent obligatoirement par un administrateur.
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
  modelStatus: () => request<ModelStatus>('/api/v1/irrigation/model-status'),
  schedule: (parcelIds: string[], windowDays = 7) => {
    const params = parcelIds.map((id) => `parcelIds=${encodeURIComponent(id)}`)
    params.push(`windowDays=${windowDays}`)
    return request<ParcelSchedule[]>(`/api/v1/irrigation/schedule?${params.join('&')}`)
  },
}

// Sondes et meteo sont servies par farm-service depuis le MVP.
export const sensorApi = {
  list: (parcelId: string) => request<SensorView[]>(`/api/v1/sensors/parcels/${parcelId}`),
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
  readings: (parcelId: string) =>
    request<SensorReading[]>(`/api/v1/readings${query({ parcelId })}`),
}

export const weatherApi = {
  observations: (parcelId: string, days = 14) =>
    request<WeatherObservationView[]>(
      `/api/v1/weather/parcels/${parcelId}/observations${query({ days })}`,
    ),
  saveObservation: (parcelId: string, body: WeatherObservationRequest) =>
    request<WeatherObservationView>(`/api/v1/weather/parcels/${parcelId}/observations`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),
}

export const forecastApi = {
  forecast: (parcelId: string, horizonDays = 7) =>
    request<ForecastView>(
      `/api/v1/forecasts/parcels/${parcelId}${query({ horizonDays })}`,
    ),
}

export type { Session }