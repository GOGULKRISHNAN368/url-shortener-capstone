import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { createLink, type CreateLinkResponse } from '../api/links'
import { validateDestinationUrl } from '../utils/urlValidation'
import './CreateLinkForm.css'

interface CreateLinkFormProps {
  onCreated: (link: CreateLinkResponse) => void
  initialDestinationUrl?: string
  autoSubmitRequestId?: string
  idempotencyKey?: string
  onSubmissionStateChange?: (state: 'submitting' | 'success' | 'error', message?: string) => void
}

export function CreateLinkForm({ initialDestinationUrl = '', autoSubmitRequestId, idempotencyKey, onSubmissionStateChange, onCreated }: CreateLinkFormProps) {
  const [destinationUrl, setDestinationUrl] = useState(initialDestinationUrl)
  const [expiry, setExpiry] = useState('')
  const [password, setPassword] = useState('')
  const [alias, setAlias] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const submittedAutoRequestRef = useRef<string | null>(null)
  const activeRequestKeyRef = useRef(idempotencyKey ?? null)

  const submitLink = useCallback(async () => {
    setError(null)

    const validationError = validateDestinationUrl(destinationUrl)
    if (validationError) {
      setError(validationError)
      onSubmissionStateChange?.('error', validationError)
      return
    }

    setIsSubmitting(true)
    onSubmissionStateChange?.('submitting')

    try {
      const requestKey = activeRequestKeyRef.current ?? crypto.randomUUID()
      activeRequestKeyRef.current = requestKey
      const createdLink = await createLink(destinationUrl.trim(), requestKey, alias || undefined,
        expiry ? new Date(expiry).toISOString() : undefined, password || undefined)
      setPassword('')
      onCreated(createdLink)
      setDestinationUrl('')
      activeRequestKeyRef.current = null
      onSubmissionStateChange?.('success')
    } catch (submitError) {
      const message = submitError instanceof Error ? submitError.message : 'Could not create the short link'
      setError(message)
      onSubmissionStateChange?.('error', message)
    } finally {
      setIsSubmitting(false)
    }
  }, [expiry, password, alias, destinationUrl, onCreated, onSubmissionStateChange])

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void submitLink()
  }

  useEffect(() => {
    if (!autoSubmitRequestId || !initialDestinationUrl || submittedAutoRequestRef.current === autoSubmitRequestId) return
    submittedAutoRequestRef.current = autoSubmitRequestId
    void submitLink()
  }, [autoSubmitRequestId, initialDestinationUrl, submitLink])

  return (
    <form className="create-link-form" onSubmit={handleSubmit}>
      <label htmlFor="alias">Custom alias (optional)</label>
      <input id="alias" value={alias} pattern="[A-Za-z0-9]{3,64}" placeholder="3–64 letters or digits"
        disabled={isSubmitting} onChange={event => { setAlias(event.target.value); activeRequestKeyRef.current = null }} />
      <details>
        <summary>Expiry and password</summary>
        <label>Expires at (local time) <input type="datetime-local" value={expiry} disabled={isSubmitting}
          onChange={e => { setExpiry(e.target.value); activeRequestKeyRef.current = null }} /></label>
        <label>Link password <input type="password" autoComplete="new-password" minLength={8} value={password}
          disabled={isSubmitting} onChange={e => { setPassword(e.target.value); activeRequestKeyRef.current = null }} /></label>
        <p>Visitors can enter any username and the link password. These settings are permanent.</p>
      </details>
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
              if (!idempotencyKey) activeRequestKeyRef.current = null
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
