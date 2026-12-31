import { csrfTokenForRequest, refreshSession } from './auth'
import { apiUrl } from './client'

export interface CreateLinkResponse {
  id: number
  originalUrl: string
  shortCode: string
  shortUrl: string
  createdAt: string
}

interface ApiError {
  message?: string
}

export async function createLink(destinationUrl: string, idempotencyKey: string): Promise<CreateLinkResponse> {
  let response = await sendCreateLink(destinationUrl, idempotencyKey)
  if (response.status === 401 && await refreshSession()) {
    response = await sendCreateLink(destinationUrl, idempotencyKey)
  }

  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not create the short link')
  }

  return response.json() as Promise<CreateLinkResponse>
}

async function sendCreateLink(destinationUrl: string, idempotencyKey: string): Promise<Response> {
  const csrfToken = await csrfTokenForRequest()
  return fetch(apiUrl('/api/links'), {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json', 'Idempotency-Key': idempotencyKey, 'X-XSRF-TOKEN': csrfToken },
    body: JSON.stringify({ destinationUrl }),
  })
}

export async function listLinks(): Promise<CreateLinkResponse[]> {
  let response = await fetch(apiUrl('/api/links'), { credentials: 'include' })
  if (response.status === 401 && await refreshSession()) {
    response = await fetch(apiUrl('/api/links'), { credentials: 'include' })
  }
  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not load your links')
  }
  return response.json() as Promise<CreateLinkResponse[]>
}
