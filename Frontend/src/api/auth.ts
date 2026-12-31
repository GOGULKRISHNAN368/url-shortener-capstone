import { apiUrl } from './client'

export interface AuthUser {
  id: number
  name: string
  email: string
  profilePicture: string | null
}
interface ApiError { message?: string }

function readCookie(name: string): string | null {
  const prefix = `${name}=`
  return document.cookie.split('; ').find((cookie) => cookie.startsWith(prefix))?.slice(prefix.length) ?? null
}

export async function getCurrentUser(): Promise<AuthUser | null> {
  const response = await fetch(apiUrl('/api/auth/me'), { credentials: 'include' })
  if (response.status === 401) return null
  if (!response.ok) throw new Error('Could not restore your Shortly session')
  return response.json() as Promise<AuthUser>
}

export async function getCsrfToken(): Promise<string> {
  const response = await fetch(apiUrl('/api/auth/csrf'), { credentials: 'include' })
  if (!response.ok) throw new Error('Could not prepare a secure request')
  const payload = await response.json() as { token: string }
  return payload.token
}

export async function csrfTokenForRequest(): Promise<string> {
  return readCookie('XSRF-TOKEN') ?? getCsrfToken()
}

export async function logout(): Promise<void> {
  const csrfToken = await csrfTokenForRequest()
  const response = await fetch(apiUrl('/api/auth/logout'), {
    method: 'POST',
    credentials: 'include',
    headers: { 'X-XSRF-TOKEN': csrfToken },
  })
  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not log out')
  }
}