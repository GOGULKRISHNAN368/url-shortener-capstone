import { refreshSession } from './auth'
import { apiUrl } from './client'

export class AnalyticsSessionExpiredError extends Error {
  constructor() { super('Your Shortly session has expired.') }
}

export interface AnalyticsOverview {
  totalClicks: number
  likelyHumanClicks: number
  estimatedUniqueVisitors: number
  returningVisitors?: number
  botRequests: number
  suspiciousTraffic: number
  unknownTraffic: number
  from: string
  to: string
  lastUpdated: string
}

export interface AnalyticsPoint { bucket: string; total: number; likelyHuman: number; bot: number; suspicious: number; unknown: number }
export interface AnalyticsBreakdown { label: string; count: number }
export interface TopLinkAnalytics { linkId: number; exactId?: string; shortCode: string; originalUrl: string; totalClicks: number; uniqueVisitors: number }

export async function getAnalyticsOverview(from: string, to: string, linkId?: number | string, signal?: AbortSignal): Promise<AnalyticsOverview> {
  return request<AnalyticsOverview>('/api/analytics/overview', { from, to, ...(linkId ? { linkId: String(linkId) } : {}) }, signal)
}

export async function getAnalyticsTimeline(from: string, to: string, linkId?: number | string, signal?: AbortSignal): Promise<AnalyticsPoint[]> {
  return request<AnalyticsPoint[]>('/api/analytics/timeline', { from, to, granularity: 'day', ...(linkId ? { linkId: String(linkId) } : {}) }, signal)
}

export async function getAnalyticsBreakdown(kind: string, from: string, to: string, linkId?: number | string, signal?: AbortSignal): Promise<AnalyticsBreakdown[]> {
  return request<AnalyticsBreakdown[]>(`/api/analytics/${kind}`, { from, to, ...(linkId ? { linkId: String(linkId) } : {}) }, signal)
}

export async function getTopLinkAnalytics(from: string, to: string, signal?: AbortSignal): Promise<TopLinkAnalytics[]> {
  return request<TopLinkAnalytics[]>('/api/analytics/top-links', { from, to, limit: '50' }, signal)
}

export async function exportAnalytics(from: string, to: string, linkId?: number | string): Promise<Blob> {
  const query = new URLSearchParams({ from, to, ...(linkId ? { linkId: String(linkId) } : {}) })
  const response = await authorizedFetch(`/api/analytics/export?${query.toString()}`)
  if (!response.ok) throw await analyticsError('/api/analytics/export', response, 'export')
  return response.blob()
}

async function request<T>(path: string, params: Record<string, string>, signal?: AbortSignal): Promise<T> {
  const query = new URLSearchParams(params)
  const response = await authorizedFetch(`${path}?${query.toString()}`, signal)
  if (!response.ok) {
    throw await analyticsError(path, response, 'load')
  }
  return response.json() as Promise<T>
}

async function analyticsError(path: string, response: Response, action: 'load' | 'export'): Promise<Error> {
  const body = await response.json().catch(() => null) as { message?: string; error?: string } | null
  const detail = body?.message ?? body?.error ?? `HTTP ${response.status} ${response.statusText}`
  const unavailable = response.status === 404
    ? ' The analytics API is unavailable; restart the backend so the analytics migration and endpoints are loaded.'
    : ''
  return new Error(`Could not ${action} analytics at ${path}: ${detail}.${unavailable}`)
}

async function authorizedFetch(path: string, signal?: AbortSignal): Promise<Response> {
  const options: RequestInit = { credentials: 'include', signal, cache: 'no-store' }
  let response = await fetch(apiUrl(path), options)
  if (response.status === 401 && !signal?.aborted && await refreshSession()) {
    response = await fetch(apiUrl(path), options)
  }
  if (response.status === 401) throw new AnalyticsSessionExpiredError()
  return response
}
