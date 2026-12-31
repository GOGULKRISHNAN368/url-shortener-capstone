const STORAGE_KEY = 'shortly.pending-link'

export type PendingLinkStatus = 'pending' | 'submitting' | 'failed'

export interface PendingLink {
  url: string
  requestId: string
  status: PendingLinkStatus
}

export function savePendingLink(link: PendingLink) {
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(link))
}

export function readPendingLink(): PendingLink | null {
  const rawValue = sessionStorage.getItem(STORAGE_KEY)
  if (!rawValue) return null

  try {
    const parsed = JSON.parse(rawValue) as Partial<PendingLink>
    if (typeof parsed.url === 'string' && typeof parsed.requestId === 'string' && parsed.status) {
      return parsed as PendingLink
    }
  } catch {
    sessionStorage.removeItem(STORAGE_KEY)
  }

  return null
}

export function clearPendingLink() {
  sessionStorage.removeItem(STORAGE_KEY)
}
