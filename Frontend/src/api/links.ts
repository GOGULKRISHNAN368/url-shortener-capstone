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

export async function createLink(destinationUrl: string): Promise<CreateLinkResponse> {
  const response = await fetch('/api/links', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ destinationUrl }),
  })

  if (!response.ok) {
    const error = await response.json().catch(() => null) as ApiError | null
    throw new Error(error?.message ?? 'Could not create the short link')
  }

  return response.json() as Promise<CreateLinkResponse>
}
