export const FULL_URL_MESSAGE = 'Enter a full URL starting with https:// or http://.'
export const UNSUPPORTED_SCHEME_MESSAGE = 'Only HTTP and HTTPS links are allowed.'

export function validateDestinationUrl(value: string): string | null {
  const normalizedUrl = value.trim()

  if (!normalizedUrl) return FULL_URL_MESSAGE

  const schemeMatch = normalizedUrl.match(/^([a-z][a-z\d+.-]*):/i)
  if (!schemeMatch) return FULL_URL_MESSAGE

  const scheme = schemeMatch[1].toLowerCase()
  if (scheme !== 'http' && scheme !== 'https') return UNSUPPORTED_SCHEME_MESSAGE
  if (!/^https?:\/\//i.test(normalizedUrl)) return 'Enter a valid HTTP or HTTPS URL.'

  try {
    const parsedUrl = new URL(normalizedUrl)
    if (!parsedUrl.hostname) return 'Enter a valid HTTP or HTTPS URL.'
  } catch {
    return 'Enter a valid HTTP or HTTPS URL.'
  }

  return null
}
