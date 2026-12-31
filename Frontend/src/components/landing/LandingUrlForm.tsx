import { useState, type FormEvent, type RefObject } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/useAuth'
import { savePendingLink } from '../../utils/pendingLink'
import { validateDestinationUrl } from '../../utils/urlValidation'

interface LandingUrlFormProps { inputRef: RefObject<HTMLInputElement | null> }

export function LandingUrlForm({ inputRef }: LandingUrlFormProps) {
  const navigate = useNavigate()
  const { user, isLoading: authLoading } = useAuth()
  const [destinationUrl, setDestinationUrl] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [activeTab, setActiveTab] = useState<'short-link' | 'qr-code'>('short-link')

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const validationError = validateDestinationUrl(destinationUrl)
    if (validationError) { setError(validationError); return }

    const requestId = crypto.randomUUID()
    savePendingLink({ url: destinationUrl.trim(), requestId, status: 'pending' })
    if (authLoading) {
      setError('Checking your Shortly session. Please try again in a moment.')
      return
    }
    navigate(user ? '/dashboard' : '/auth', { state: user ? { pendingUrl: destinationUrl.trim(), pendingRequestId: requestId } : undefined })
  }

  return (
    <div className="hero-tool" id="shorten">
      <div className="hero-tabs" role="tablist" aria-label="Link tools">
        <button className={activeTab === 'short-link' ? 'active' : ''} type="button" role="tab" aria-selected={activeTab === 'short-link'} onClick={() => setActiveTab('short-link')}><LinkIcon /> Short link</button>
        <button className={activeTab === 'qr-code' ? 'active' : ''} type="button" role="tab" aria-selected={activeTab === 'qr-code'} onClick={() => setActiveTab('qr-code')}><QrIcon /> QR code <span className="tab-badge">Soon</span></button>
      </div>
      {activeTab === 'short-link' ? <form className="hero-form" onSubmit={handleSubmit} noValidate>
        <div className="hero-form-heading"><span className="tool-kicker">SHORTLY / URL SHORTENER</span><h2>Shorten your long link</h2><p>Create a short, shareable link in seconds.</p></div>
        <label htmlFor="landing-destination">Paste your long URL</label>
        <div className="hero-input-row"><input ref={inputRef} id="landing-destination" type="text" inputMode="url" value={destinationUrl} onChange={(event) => { setDestinationUrl(event.target.value); setError(null) }} placeholder="https://example.com/your-long-destination-url" aria-invalid={Boolean(error)} aria-describedby={error ? 'landing-url-error' : undefined} /><button type="submit">Shorten URL <ArrowIcon /></button></div>
        {error ? <p className="landing-form-error" id="landing-url-error" role="alert">{error}</p> : <p className="hero-form-note"><CheckIcon /> Free to get started. No credit card required.</p>}
      </form> : <div className="qr-coming-soon"><div className="qr-placeholder"><QrIcon /></div><span className="tool-kicker">COMING SOON</span><h2>Turn every touchpoint into a scan.</h2><p>QR codes are on the way. Soon you’ll be able to bring your Shortly links into the physical world.</p></div>}
    </div>
  )
}

function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function QrIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 14h2v6h-6v-2h4z" /></svg> }
function ArrowIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6" /></svg> }
function CheckIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m5 12 4 4L19 6" /></svg> }
