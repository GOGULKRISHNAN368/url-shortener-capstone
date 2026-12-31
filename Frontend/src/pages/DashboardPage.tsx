import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { listLinks, type CreateLinkResponse } from '../api/links'
import { useAuth } from '../context/useAuth'
import { CreateLinkForm } from '../components/CreateLinkForm'
import { LinkCard } from '../components/LinkCard'
import { LinksToolbar } from '../components/LinksToolbar'
import { Sidebar } from '../components/Sidebar'
import type { LinkItem } from '../data/links'
import { clearPendingLink, readPendingLink, savePendingLink, type PendingLink } from '../utils/pendingLink'
import '../App.css'
import './DashboardPage.css'

interface DashboardLocationState { pendingUrl?: string; pendingRequestId?: string }

export function DashboardPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const { user, logout } = useAuth()
  const routeState = location.state as DashboardLocationState | null
  const [links, setLinks] = useState<LinkItem[]>([])
  const [createdShortUrl, setCreatedShortUrl] = useState<string | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [pendingLink, setPendingLink] = useState<PendingLink | null>(() => {
    const storedPending = readPendingLink()
    if (!routeState?.pendingUrl || !routeState.pendingRequestId) return storedPending
    return storedPending?.requestId === routeState.pendingRequestId
      ? storedPending
      : { url: routeState.pendingUrl, requestId: routeState.pendingRequestId, status: 'pending' }
  })

  useEffect(() => {
    let active = true
    void listLinks()
      .then((createdLinks) => { if (active) setLinks(createdLinks.map(toLinkItem)) })
      .catch((error) => { if (active) setLoadError(error instanceof Error ? error.message : 'Could not load your links') })
    return () => { active = false }
  }, [])

  function handleCreatedLink(createdLink: CreateLinkResponse) {
    const destination = new URL(createdLink.originalUrl)
    const newLink: LinkItem = {
      id: createdLink.id, title: destination.hostname, shortUrl: createdLink.shortUrl,
      destination: createdLink.originalUrl, description: 'Created just now.', category: 'Work',
      clicks: 0, updatedAt: 'Created just now', accent: '#e8e2ff',
    }
    setLinks((currentLinks) => [newLink, ...currentLinks])
    setCreatedShortUrl(createdLink.shortUrl)
    clearPendingLink()
    setPendingLink(null)
  }

  function handleSubmissionStateChange(state: 'submitting' | 'success' | 'error') {
    if (!pendingLink || state === 'success') return
    const nextPending = { ...pendingLink, status: state === 'submitting' ? 'submitting' : 'failed' } as PendingLink
    savePendingLink(nextPending)
    setPendingLink(nextPending)
  }

  async function handleLogout() {
    try {
      await logout()
      clearPendingLink()
      navigate('/', { replace: true })
    } catch (error) {
      setLoadError(error instanceof Error ? error.message : 'Could not log out')
    }
  }

  if (!user) return null

  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar">
          <button className="icon-button mobile-menu" type="button" aria-label="Open navigation"><MenuIcon /></button>
          <div className="topbar-spacer" />
          <button className="notification-button" type="button" aria-label="View notifications"><BellIcon /><span className="notification-dot" /></button>
          <button className="topbar-profile" type="button" onClick={() => void handleLogout()} title="Log out"><ProfileAvatar name={user.name} picture={user.profilePicture} small /><div className="topbar-profile-copy"><strong>{user.name}</strong><span>{user.email}</span></div><ChevronDownIcon /></button>
        </header>
        <div className="content-wrap">
          <section className="profile-header" aria-labelledby="welcome-heading">
            <ProfileAvatar name={user.name} picture={user.profilePicture} />
            <div className="profile-copy"><p className="eyebrow">Personal workspace</p><h1 id="welcome-heading">Good morning, {user.name.split(' ')[0]} <span aria-hidden="true">👋</span></h1><p>Keep your favorite links organized and ready to share.</p></div>
            <CreateLinkForm initialDestinationUrl={pendingLink?.url} autoSubmitRequestId={pendingLink?.status === 'pending' ? pendingLink.requestId : undefined} idempotencyKey={pendingLink?.requestId} onSubmissionStateChange={handleSubmissionStateChange} onCreated={handleCreatedLink} />
          </section>
          <section className="stats-grid" aria-label="Link overview">
            <div className="stat-card"><div className="stat-icon purple"><LinkIcon /></div><div><span>Total links</span><strong>{links.length}</strong></div><span className="stat-change positive">Your workspace</span></div>
            <div className="stat-card"><div className="stat-icon blue"><ChartIcon /></div><div><span>Total clicks</span><strong>—</strong></div><span className="stat-change">Analytics soon</span></div>
            <div className="stat-card"><div className="stat-icon green"><UsersIcon /></div><div><span>Link visitors</span><strong>—</strong></div><span className="stat-change">Analytics soon</span></div>
          </section>
          <section className="links-section" aria-labelledby="links-heading"><LinksToolbar totalLinks={links.length} />{loadError && <p className="created-link-message" role="alert">{loadError}</p>}<div className="links-list">{links.map((link) => <LinkCard key={link.id} link={link} />)}</div></section>
          {createdShortUrl && <p className="created-link-message" role="status" aria-live="polite">Short link created: <a href={createdShortUrl}>{createdShortUrl}</a></p>}
        </div>
      </main>
    </div>
  )
}

function toLinkItem(createdLink: CreateLinkResponse): LinkItem {
  const destination = new URL(createdLink.originalUrl)
  return { id: createdLink.id, title: destination.hostname, shortUrl: createdLink.shortUrl, destination: createdLink.originalUrl, description: 'Created in your workspace.', category: 'Work', clicks: 0, updatedAt: new Date(createdLink.createdAt).toLocaleDateString(), accent: '#e8e2ff' }
}

function ProfileAvatar({ name, picture, small = false }: { name: string; picture: string | null; small?: boolean }) {
  return picture ? <img className={`avatar${small ? ' avatar-small' : ' avatar-large'} profile-picture`} src={picture} alt="" referrerPolicy="no-referrer" /> : <div className={`avatar${small ? ' avatar-small' : ' avatar-large'}`}>{name.trim().charAt(0).toUpperCase()}</div>
}

function MenuIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16" /></svg> }
function BellIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" /></svg> }
function ChevronDownIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m6 9 6 6 6-6" /></svg> }
function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ChartIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 19V5M4 19h16M8 16v-4M12 16V8M16 16v-7" /></svg> }
function UsersIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16 20v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1M9.5 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM17 11a3 3 0 1 0 0-6M21 20v-1a4 4 0 0 0-3-3.87" /></svg> }
