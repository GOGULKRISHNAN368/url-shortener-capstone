import { useState, type FormEvent } from 'react'
import { createLink, type CreateLinkResponse } from '../api/links'
import './CreateLinkForm.css'

interface CreateLinkFormProps {
  onCreated: (link: CreateLinkResponse) => void
}

const FULL_URL_MESSAGE = 'Enter a full URL starting with https:// or http://.'
const UNSUPPORTED_SCHEME_MESSAGE = 'Only HTTP and HTTPS links are allowed.'

function validateDestinationUrl(value: string): string | null {
  const normalizedUrl = value.trim()

  if (!normalizedUrl) {
    return FULL_URL_MESSAGE
  }

  const schemeMatch = normalizedUrl.match(/^([a-z][a-z\d+.-]*):/i)
  if (!schemeMatch) {
    return FULL_URL_MESSAGE
  }

  const scheme = schemeMatch[1].toLowerCase()
  if (scheme !== 'http' && scheme !== 'https') {
    return UNSUPPORTED_SCHEME_MESSAGE
  }

  if (!/^https?:\/\//i.test(normalizedUrl)) {
    return 'Enter a valid HTTP or HTTPS URL.'
  }

  try {
    const parsedUrl = new URL(normalizedUrl)
    if (!parsedUrl.hostname) {
      return 'Enter a valid HTTP or HTTPS URL.'
    }
  } catch {
    return 'Enter a valid HTTP or HTTPS URL.'
  }

  return null
}

export function CreateLinkForm({ onCreated }: CreateLinkFormProps) {
  const [destinationUrl, setDestinationUrl] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)

    const validationError = validateDestinationUrl(destinationUrl)
    if (validationError) {
      setError(validationError)
      return
    }

    setIsSubmitting(true)

    try {
      const createdLink = await createLink(destinationUrl.trim())
      onCreated(createdLink)
      setDestinationUrl('')
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : 'Could not create the short link')
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <form className="create-link-form" onSubmit={handleSubmit}>
      <label htmlFor="destination-url">Destination URL</label>
      <div className="create-link-controls">
        <div className="create-link-input-group">
          <input
            id="destination-url"
            type="text"
            inputMode="url"
            value={destinationUrl}
            onChange={(event) => {
              setDestinationUrl(event.target.value)
              setError(null)
            }}
            placeholder="https://example.com"
            aria-invalid={Boolean(error)}
            aria-describedby={error ? 'destination-url-error' : undefined}
            disabled={isSubmitting}
          />
          {error && <p id="destination-url-error" className="create-link-error" role="alert">{error}</p>}
        </div>
        <button className="primary-button" type="submit" disabled={isSubmitting}>
          <PlusIcon />
          {isSubmitting ? 'Creating...' : 'Create link'}
        </button>
      </div>
    </form>
  )
}

function PlusIcon() {
  return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
}
