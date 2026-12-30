import { useState, type FormEvent } from 'react'
import { createLink, type CreateLinkResponse } from '../api/links'
import './CreateLinkForm.css'

interface CreateLinkFormProps {
  onCreated: (link: CreateLinkResponse) => void
}

export function CreateLinkForm({ onCreated }: CreateLinkFormProps) {
  const [destinationUrl, setDestinationUrl] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setIsSubmitting(true)

    try {
      const createdLink = await createLink(destinationUrl)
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
        <input
          id="destination-url"
          type="url"
          required
          value={destinationUrl}
          onChange={(event) => setDestinationUrl(event.target.value)}
          placeholder="https://example.com"
          disabled={isSubmitting}
        />
        <button className="primary-button" type="submit" disabled={isSubmitting}>
          <PlusIcon />
          {isSubmitting ? 'Creating...' : 'Create link'}
        </button>
      </div>
      {error && <p className="create-link-error" role="alert">{error}</p>}
    </form>
  )
}

function PlusIcon() {
  return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
}
