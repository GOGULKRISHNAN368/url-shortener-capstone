import { changeLink } from '../api/links'
import { QRCodeSVG } from 'qrcode.react'
import { useEffect, useRef, useState } from 'react'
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
  const dialog = useRef<HTMLDialogElement>(null)
  const actions = useRef<HTMLDivElement>(null)
  const menuTrigger = useRef<HTMLButtonElement>(null)
  const [qrOpen, setQrOpen] = useState(false)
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
  const [openAbove, setOpenAbove] = useState(false)

  function showQr() {
    setMenuOpen(false)
    setQrOpen(true)
    dialog.current?.showModal()
  }

  useEffect(() => {
    if (!menuOpen) return
    function dismiss(event: Event) {
      if (!actions.current?.contains(event.target as Node)) setMenuOpen(false)
    }
    function escape(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setMenuOpen(false)
        menuTrigger.current?.focus()
      }
    }
    document.addEventListener('pointerdown', dismiss)
    document.addEventListener('focusin', dismiss)
    document.addEventListener('keydown', escape)
    return () => {
      document.removeEventListener('pointerdown', dismiss)
      document.removeEventListener('focusin', dismiss)
      document.removeEventListener('keydown', escape)
    }
  }, [menuOpen])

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
        <div className="link-title-row"><h3 title={link.title}>{link.title}</h3><span>Created {formatDate(link.createdAt)}</span></div>
        <a className="short-url" title={link.shortUrl} href={link.shortUrl} target="_blank" rel="noopener noreferrer"><span>{link.shortUrl.slice(0, link.shortUrl.length - code.length)}</span><b>{code}</b></a>
        <a className="destination" title={link.destination} href={link.destination} target="_blank" rel="noopener noreferrer">↗ {link.destination}</a>
      </div>
      <div className="link-metrics"><span className="click-count"><ChartIcon /> {link.clicks.toLocaleString()} clicks</span><span>{link.uniqueVisitors.toLocaleString()} estimated visitors</span></div>
      <div className="link-actions">
        <button type="button" onClick={() => void copyShortUrl()} aria-label={`Copy ${link.shortUrl}`} title={copyState === 'copied' ? 'Copied' : 'Copy short URL'}><CopyIcon /></button>
        <a className="link-action-button" href={link.shortUrl} target="_blank" rel="noopener noreferrer" aria-label={`Open ${link.shortUrl} in a new tab`} title="Open short URL"><ExternalIcon /></a>
        <Link className="link-action-button" to={`/dashboard/analytics?linkId=${link.id}`} aria-label={`View analytics for ${link.title}`} title="View analytics"><ChartIcon /></Link>
        <button className="qr-trigger" type="button" onClick={showQr} aria-haspopup="dialog" aria-label={`QR code for ${link.shortUrl}`}><QrIcon /> QR code</button>
        <div className="more-actions" ref={actions}>
          <button ref={menuTrigger} type="button" onClick={event => {
            const { top, bottom } = event.currentTarget.getBoundingClientRect()
            setOpenAbove(window.innerHeight - bottom < 190 && top > window.innerHeight - bottom)
            setMenuOpen(open => !open)
          }} aria-label={`More actions for ${link.title}`} aria-expanded={menuOpen} title="More actions"><MoreIcon /></button>
          {menuOpen && <div className={openAbove ? 'more-menu above' : 'more-menu'}>
            <Link to={'/preview/'+encodeURIComponent(link.shortUrl.split('/').pop() ?? '')}><ExternalIcon />Preview destination</Link>
            <button type="button" onClick={()=>{ setEditing('edit'); setMenuOpen(false) }}><EditIcon />Edit destination</button>
            <button type="button" onClick={showQr}><QrIcon />QR code</button>
            <button className="remove-link" type="button" onClick={()=>{ setEditing('delete'); setMenuOpen(false) }}><TrashIcon />Delete link</button>
          </div>}
        </div>
      </div>
      <dialog ref={dialog} className="qr-dialog" aria-label="Link QR code" onClose={() => setQrOpen(false)}>
        <header>
          <h2>QR code</h2>
          <button type="button" onClick={() => dialog.current?.close()} aria-label="Close QR code">×</button>
        </header>
        <p>Scan to open this short link</p>
        <div className="qr-preview">
          {qrOpen && <QRCodeSVG ref={qr} value={link.shortUrl} size={256} marginSize={4} fgColor={ink} title={link.shortUrl} />}
        </div>
        <p className="qr-address">{link.shortUrl}</p>
        <label>QR colour
          <span style={{backgroundColor: ink}} />
          <select value={ink} onChange={event => setInk(event.target.value)}>
            <option value="#462586">Purple</option>
            <option value="#101010">Black</option>
          </select>
        </label>
        <button className="qr-download" type="button" onClick={downloadQr}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5" /></svg>
          Download SVG
        </button>
      </dialog>
      {editing && <form className={`link-editor ${editing}`} onSubmit={async e=>{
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
function QrIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h3v3h-3zM21 14v7h-4M14 21h.1" /></svg> }
function EditIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 20l1-5L17 3l4 4L9 19zM14 6l4 4" /></svg> }
function TrashIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7m4-7v7" /></svg> }
function MoreIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="5" cy="12" r="1" /><circle cx="12" cy="12" r="1" /><circle cx="19" cy="12" r="1" /></svg> }
