import { csrfTokenForRequest } from './auth'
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
  const csrfToken = await csrfTokenForRequest()
  const response = await fetch(apiUrl('/api/links'), {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json', 'Idempotency-Key': idempotencyKey, 'X-XSRF-TOKEN': csrfToken },
    body: JSON.stringify({ destinationUrl }),
  })

  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not create the short link')
  }

  return response.json() as Promise<CreateLinkResponse>
}

export async function listLinks(): Promise<CreateLinkResponse[]> {
  const response = await fetch(apiUrl('/api/links'), { credentials: 'include' })
  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not load your links')
  }
  return response.json() as Promise<CreateLinkResponse[]>
}
