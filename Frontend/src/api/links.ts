import { csrfTokenForRequest, refreshSession } from './auth'
import { apiUrl } from './client'

export interface CreateLinkResponse {
  id: number
  exactId?: string
  originalUrl: string
  shortCode: string
  shortUrl: string
  createdAt: string
  totalClicks: number
  uniqueVisitors: number
}

export interface LinkPageResponse {
  content: CreateLinkResponse[]
  totalElements: number
  page: number
  size: number
  totalPages: number
}

export interface ListLinksOptions {
  page?: number
  size?: number
  search?: string
  sort?: 'newest' | 'oldest'
}

interface ApiError {
  message?: string
}

export async function createLink(destinationUrl: string, idempotencyKey: string, alias?: string, expiresAt?: string, password?: string): Promise<CreateLinkResponse> {
  let response = await sendCreateLink(destinationUrl, idempotencyKey, alias, expiresAt, password)
  if (response.status === 401 && await refreshSession()) {
    response = await sendCreateLink(destinationUrl, idempotencyKey, alias, expiresAt, password)
  }

  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not create the short link')
  }

  return response.json() as Promise<CreateLinkResponse>
}

async function sendCreateLink(destinationUrl: string, idempotencyKey: string, alias?: string, expiresAt?: string, password?: string): Promise<Response> {
  const csrfToken = await csrfTokenForRequest()
  return fetch(apiUrl('/api/links'), {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json', 'Idempotency-Key': idempotencyKey, 'X-XSRF-TOKEN': csrfToken },
    body: JSON.stringify({ destinationUrl, alias, expiresAt, password }),
  })
}

export async function listLinks(options: ListLinksOptions = {}, signal?: AbortSignal): Promise<LinkPageResponse> {
  const params = new URLSearchParams({
    page: String(options.page ?? 0),
    size: String(options.size ?? 20),
    search: options.search ?? '',
    sort: options.sort ?? 'newest',
  })
  const request = () => fetch(apiUrl(`/api/links?${params.toString()}`), { credentials: 'include', signal, cache: 'no-store' })
  let response = await request()
  if (response.status === 401 && !signal?.aborted && await refreshSession()) {
    response = await request()
  }
  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not load your links')
  }
  return response.json() as Promise<LinkPageResponse>
}

export async function changeLink(code: string, destinationUrl?: string) {
  async function send() {
    return fetch(apiUrl('/api/links/by-code/' + encodeURIComponent(code)), {
      method: destinationUrl === undefined ? 'DELETE' : 'PATCH',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': await csrfTokenForRequest() },
      body: destinationUrl === undefined ? undefined : JSON.stringify({ destinationUrl }),
    })
  }
  let response = await send()
  if (response.status === 401 && await refreshSession()) response = await send()
  if (!response.ok) throw new Error((await response.json().catch(() => null))?.message ?? 'Unable to change this link.')
}
