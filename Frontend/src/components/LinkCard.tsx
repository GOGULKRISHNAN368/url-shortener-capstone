import './LinkCard.css'
import type { LinkItem } from '../data/links'

interface LinkCardProps { link: LinkItem }

export function LinkCard({ link }: LinkCardProps) {
  return (
    <article className="link-card">
      <div className="link-favicon" style={{ backgroundColor: link.accent }}><LinkGlyph /></div>
      <div className="link-details">
        <div className="link-title-row"><h3>{link.title}</h3><span className={`category-badge ${link.category.toLowerCase()}`}>{link.category}</span></div>
        <p className="short-url">{link.shortUrl}<span className="destination">↗ {link.destination}</span></p>
        <p className="link-description">{link.description}</p>
      </div>
      <div className="link-metrics"><span className="click-count"><ChartIcon /> {link.clicks.toLocaleString()} clicks</span><span>{link.updatedAt}</span></div>
      <div className="link-actions">
        <button type="button" aria-label={`Copy ${link.title} link`}><CopyIcon /></button>
        <button type="button" aria-label={`Open ${link.title} link`}><ExternalIcon /></button>
        <button type="button" aria-label={`More actions for ${link.title}`}><MoreIcon /></button>
      </div>
    </article>
  )
}

function LinkGlyph() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ChartIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 19V5M4 19h16M8 16v-4M12 16V8M16 16v-7" /></svg> }
function CopyIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="8" y="8" width="11" height="11" rx="2" /><path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2" /></svg> }
function ExternalIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 4h6v6M20 4l-9 9" /><path d="M18 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h5" /></svg> }
function MoreIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="5" cy="12" r="1" /><circle cx="12" cy="12" r="1" /><circle cx="19" cy="12" r="1" /></svg> }
