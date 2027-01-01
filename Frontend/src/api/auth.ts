import { apiUrl } from './client'

export interface AuthUser {
  id: number
  name: string
  email: string
  profilePicture: string | null
}
interface ApiError { message?: string }

export class AuthUnavailableError extends Error {
  constructor(message = 'Authentication service is temporarily unavailable. Please retry.') {
    super(message)
    this.name = 'AuthUnavailableError'
  }
}

type AuthEvent = { type: 'session-refreshed' | 'logged-out' }
const authChannel = typeof BroadcastChannel !== 'undefined' ? new BroadcastChannel('shortly-auth') : null
const refreshLockKey = 'shortly.auth.refresh-lock'
const tabId = crypto.randomUUID()
let refreshPromise: Promise<boolean> | null = null

export function subscribeToAuthEvents(listener: (event: AuthEvent) => void): () => void {
  if (!authChannel) return () => undefined
  const handler = (event: MessageEvent<AuthEvent>) => listener(event.data)
  authChannel.addEventListener('message', handler)
  return () => authChannel.removeEventListener('message', handler)
}

export function notifyLoggedOut() {
  authChannel?.postMessage({ type: 'logged-out' } satisfies AuthEvent)
}

function readCookie(name: string): string | null {
  const prefix = `${name}=`
  return document.cookie.split('; ').find((cookie) => cookie.startsWith(prefix))?.slice(prefix.length) ?? null
}

export async function getCurrentUser(): Promise<AuthUser | null> {
  const response = await fetch(apiUrl('/api/auth/me'), { credentials: 'include' })
  if (response.status === 401) return null
  if (response.status === 503) throw new AuthUnavailableError()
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
    if (response.status === 503) throw new AuthUnavailableError('Logout is temporarily unavailable. Please retry.')
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not log out')
  }
}

export async function refreshSession(): Promise<boolean> {
  if (refreshPromise) return refreshPromise
  refreshPromise = refreshSessionOnce().finally(() => { refreshPromise = null })
  return refreshPromise
}

async function refreshSessionOnce(): Promise<boolean> {
  const lockOwner = acquireRefreshLock()
  if (!lockOwner) {
    await waitForRefreshLock()
    return getCurrentUser().then((user) => user !== null)
  }

  try {
    const csrfToken = await csrfTokenForRequest()
    const response = await fetch(apiUrl('/api/auth/refresh'), {
      method: 'POST',
      credentials: 'include',
      headers: { 'X-XSRF-TOKEN': csrfToken },
    })
    if (response.status === 401) {
      notifyLoggedOut()
      return false
    }
    if (response.status === 503) throw new AuthUnavailableError()
    if (!response.ok) throw new Error('Could not refresh your Shortly session')
    authChannel?.postMessage({ type: 'session-refreshed' } satisfies AuthEvent)
    return true
  } finally {
    releaseRefreshLock()
  }
}

function acquireRefreshLock(): boolean {
  const now = Date.now()
  try {
    const current = JSON.parse(localStorage.getItem(refreshLockKey) ?? 'null') as { owner?: string; expiresAt?: number } | null
    if (current?.owner && current.owner !== tabId && (current.expiresAt ?? 0) > now) return false
    localStorage.setItem(refreshLockKey, JSON.stringify({ owner: tabId, expiresAt: now + 5000 }))
    return true
  } catch {
    return true
  }
}

function releaseRefreshLock() {
  try {
    const current = JSON.parse(localStorage.getItem(refreshLockKey) ?? 'null') as { owner?: string } | null
    if (current?.owner === tabId) localStorage.removeItem(refreshLockKey)
  } catch {
    // Storage may be unavailable; the short lock expiry prevents a permanent block.
  }
}

function waitForRefreshLock(): Promise<void> {
  return new Promise((resolve) => {
    const startedAt = Date.now()
    const check = () => {
      try {
        const current = JSON.parse(localStorage.getItem(refreshLockKey) ?? 'null') as { expiresAt?: number } | null
        if (!current?.expiresAt || current.expiresAt <= Date.now() || Date.now() - startedAt >= 5000) {
          resolve()
          return
        }
      } catch {
        resolve()
        return
      }
      window.setTimeout(check, 100)
    }
    check()
  })
}
