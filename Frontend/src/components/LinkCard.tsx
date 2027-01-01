import { changeLink } from '../api/links'
import { QRCodeSVG } from 'qrcode.react'
import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import './LinkCard.css'
import type { LinkItem } from '../data/links'

interface LinkCardProps { link: LinkItem }

export function LinkCard({ link }: LinkCardProps) {
  const [copyState, setCopyState] = useState<'idle' | 'copied' | 'failed'>('idle')
  const [editing, setEditing] = useState<'edit'|'delete'|null>(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const code = link.shortUrl.split('/').pop() ?? ''
  const qr = useRef<SVGSVGElement>(null)
  const [ink, setInk] = useState('#462586')
  function downloadQr() {
    if (!qr.current) return
    const image = new Blob([new XMLSerializer().serializeToString(qr.current)], { type: 'image/svg+xml' })
    const anchor = document.createElement('a')
    anchor.href = URL.createObjectURL(image)
    anchor.download = 'shortly.svg'
    anchor.click()
    window.setTimeout(() => URL.revokeObjectURL(anchor.href), 1000)
  }
  const [menuOpen, setMenuOpen] = useState(false)

  async function copyShortUrl() {
    try {
      if (!navigator.clipboard) throw new Error('Clipboard unavailable')
      await navigator.clipboard.writeText(link.shortUrl)
      setCopyState('copied')
      window.setTimeout(() => setCopyState('idle'), 2200)
    } catch {
      setCopyState('failed')
      window.setTimeout(() => setCopyState('idle'), 3000)
    }
  }

  return (
    <article className="link-card">
      <div className="link-favicon"><LinkGlyph /></div>
      <div className="link-details">
        <div className="link-title-row"><h3>{link.title}</h3><span className="category-badge">Link</span></div>
        <a className="short-url" href={link.shortUrl} target="_blank" rel="noopener noreferrer">{link.shortUrl}</a>
        <a className="destination" href={link.destination} target="_blank" rel="noopener noreferrer">↗ {link.destination}</a>
        <p className="link-description">Created {formatDate(link.createdAt)}</p>
      </div>
      <div className="link-metrics"><span className="click-count"><ChartIcon /> {link.clicks.toLocaleString()} clicks</span><span>{link.uniqueVisitors.toLocaleString()} estimated visitors</span></div>
      <div className="link-actions">
        <button type="button" onClick={() => void copyShortUrl()} aria-label={`Copy ${link.shortUrl}`} title={copyState === 'copied' ? 'Copied' : 'Copy short URL'}><CopyIcon /></button>
        <a className="link-action-button" href={link.shortUrl} target="_blank" rel="noopener noreferrer" aria-label={`Open ${link.shortUrl} in a new tab`} title="Open short URL"><ExternalIcon /></a>
        <Link className="link-action-button" to={`/dashboard/analytics?linkId=${link.id}`} aria-label={`View analytics for ${link.title}`} title="View analytics"><ChartIcon /></Link>
        <div className="more-actions">
          <button type="button" onClick={() => setMenuOpen((open) => !open)} aria-label={`More actions for ${link.title}`} aria-expanded={menuOpen} title="More actions"><MoreIcon /></button>
          {menuOpen && <div className="more-menu" style={{ padding: 16, width: 206 }}>
            <Link to={'/preview/'+encodeURIComponent(link.shortUrl.split('/').pop() ?? '')}>Preview destination</Link>
            <button type="button" onClick={()=>{ setEditing('edit'); setMenuOpen(false) }}>Edit destination</button>
            <button type="button" onClick={()=>{ setEditing('delete'); setMenuOpen(false) }}>Delete link</button>
            <QRCodeSVG ref={qr} value={link.shortUrl} size={168} marginSize={4} fgColor={ink} title={link.shortUrl} />
            <label>QR colour <select value={ink} onChange={event => setInk(event.target.value)}>
              <option value="#462586">Purple</option><option value="#101010">Black</option>
            </select></label>
            <button type="button" onClick={downloadQr}>Download SVG</button>
          </div>}
        </div>
      </div>
      {editing && <form style={{gridColumn:'1 / -1',flexBasis:'100%'}} onSubmit={async e=>{
        e.preventDefault()
        const destination = new FormData(e.currentTarget).get('destination')
        setSaving(true)
        try {
          await changeLink(code, editing==='edit' ? String(destination) : undefined)
          window.location.reload()
        } catch (err) {
          setError(err instanceof Error ? err.message : 'Please retry.')
          setSaving(false)
        }
      }}>
        {editing==='edit' ? <label>Destination <input name="destination" type="url" required defaultValue={link.destination}/></label>
          : <p>Disable {code} permanently? Its short code cannot be reused.</p>}
        <button type="submit" disabled={saving}>{editing==='edit'?'Save destination':'Confirm deletion'}</button>
        <button type="button" disabled={saving} onClick={()=>{setEditing(null);setError('')}}>Cancel</button>
        {error && <p role="alert">{error}</p>}
      </form>}
      {copyState !== 'idle' && <p className={`copy-status ${copyState}`} role={copyState === 'failed' ? 'alert' : 'status'} aria-live="polite">{copyState === 'copied' ? 'Short URL copied' : 'Could not copy. Check browser permissions.'}</p>}
    </article>
  )
}

function formatDate(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'date unavailable' : date.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}

function LinkGlyph() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ChartIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 19V5M4 19h16M8 16v-4M12 16V8M16 16v-7" /></svg> }
function CopyIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="8" y="8" width="11" height="11" rx="2" /><path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2" /></svg> }
function ExternalIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 4h6v6M20 4l-9 9" /><path d="M18 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h5" /></svg> }
function MoreIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="5" cy="12" r="1" /><circle cx="12" cy="12" r="1" /><circle cx="19" cy="12" r="1" /></svg> }
