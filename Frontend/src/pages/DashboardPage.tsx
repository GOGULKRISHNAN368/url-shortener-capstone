import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { listLinks, type CreateLinkResponse } from '../api/links'
import { getAnalyticsOverview, type AnalyticsOverview } from '../api/analytics'
import { useAuth } from '../context/useAuth'
import { CreateLinkForm } from '../components/CreateLinkForm'
import { DashboardLayout } from '../components/DashboardLayout'
import { LinkCard } from '../components/LinkCard'
import type { LinkItem } from '../data/links'
import { clearPendingLink, readPendingLink, savePendingLink, type PendingLink } from '../utils/pendingLink'
import { useVisiblePolling } from '../utils/useVisiblePolling'
import '../App.css'
import './DashboardPage.css'
import './MyLinksPage.css'

interface DashboardLocationState { pendingUrl?: string; pendingRequestId?: string }

export function DashboardPage() {
  const location = useLocation()
  const { user } = useAuth()
  const routeState = location.state as DashboardLocationState | null
  const [links, setLinks] = useState<LinkItem[]>([])
  const [totalLinks, setTotalLinks] = useState(0)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const [analyticsSummary, setAnalyticsSummary] = useState<AnalyticsOverview | null>(null)
  const [revision, setRevision] = useState(0)
  const [pendingLink, setPendingLink] = useState<PendingLink | null>(() => {
    const storedPending = readPendingLink()
    if (!routeState?.pendingUrl || !routeState.pendingRequestId) return storedPending
    return storedPending?.requestId === routeState.pendingRequestId
      ? storedPending
      : { url: routeState.pendingUrl, requestId: routeState.pendingRequestId, status: 'pending' }
  })

  const fetchRecentLinks = useVisiblePolling(async (signal) => {
    const to = new Date().toISOString().slice(0, 10)
    const fromDate = new Date(); fromDate.setUTCDate(fromDate.getUTCDate() - 29)
    const [recent, summary] = await Promise.allSettled([
      listLinks({ page: 0, size: 5, sort: 'newest' }, signal),
      getAnalyticsOverview(fromDate.toISOString().slice(0, 10), to, undefined, signal),
    ])
    if (signal.aborted) return
    if (recent.status === 'fulfilled') {
      setLinks(recent.value.content.map(toLinkItem))
      setTotalLinks(recent.value.totalElements)
      setLoadError(null)
    } else {
      setLoadError(recent.reason instanceof Error ? recent.reason.message : 'Could not load your links')
    }
    if (summary.status === 'fulfilled') setAnalyticsSummary(summary.value)
    setIsLoading(false)
  }, { queryKey: String(revision) })

  function handleCreatedLink(createdLink: CreateLinkResponse) {
    setLinks((currentLinks) => [toLinkItem(createdLink), ...currentLinks].slice(0, 5))
    setTotalLinks((count) => count + 1)
    setRevision((value) => value + 1)
    clearPendingLink()
    setPendingLink(null)
  }

  function handleSubmissionStateChange(state: 'submitting' | 'success' | 'error') {
    if (!pendingLink || state === 'success') return
    const nextPending = { ...pendingLink, status: state === 'submitting' ? 'submitting' : 'failed' } as PendingLink
    savePendingLink(nextPending)
    setPendingLink(nextPending)
  }

  if (!user) return null

  return (
    <DashboardLayout>
      <section className="profile-header" aria-labelledby="welcome-heading">
        <ProfileAvatar name={user.name} picture={user.profilePicture} />
        <div className="profile-copy"><p className="eyebrow">Overview</p><h1 id="welcome-heading">Welcome, {user.name.split(' ')[0]}</h1><p>Keep your favorite links organized and ready to share.</p></div>
        <CreateLinkForm initialDestinationUrl={pendingLink?.url} autoSubmitRequestId={pendingLink?.status === 'pending' ? pendingLink.requestId : undefined} idempotencyKey={pendingLink?.requestId} onSubmissionStateChange={handleSubmissionStateChange} onCreated={handleCreatedLink} />
      </section>
      <section className="stats-grid" aria-label="Link overview">
        <div className="stat-card"><div className="stat-icon purple"><LinkIcon /></div><div><span>Total links</span><strong>{totalLinks}</strong></div><span className="stat-change positive">Your workspace</span></div>
        <div className="stat-card"><div className="stat-icon blue"><ChartIcon /></div><div><span>Total clicks</span><strong>{analyticsSummary?.totalClicks.toLocaleString() ?? '—'}</strong></div><span className="stat-change">Last 30 days</span></div>
        <div className="stat-card"><div className="stat-icon green"><UsersIcon /></div><div><span>Link visitors</span><strong>{analyticsSummary?.estimatedUniqueVisitors.toLocaleString() ?? '—'}</strong></div><span className="stat-change">Estimated</span></div>
      </section>
      <section className="links-section" aria-labelledby="links-heading">
        <div className="recent-links-heading"><div><h2 id="links-heading">Recent links</h2><span>{totalLinks} total links</span></div><Link className="secondary-button" to="/dashboard/links">View all links <span aria-hidden="true">→</span></Link></div>
        {loadError && <div className="inline-error" role="alert"><span>{loadError}</span><button type="button" onClick={() => { setIsLoading(true); setLoadError(null); fetchRecentLinks() }}>Retry</button></div>}
        {isLoading ? <div className="links-state" role="status">Loading your links…</div> : links.length === 0 && !loadError ? <div className="links-state"><strong>No links yet</strong><span>Create your first short link above.</span></div> : <div className="links-list">{links.map((link) => <LinkCard key={link.id} link={link} />)}</div>}
      </section>
    </DashboardLayout>
  )
}

function toLinkItem(createdLink: CreateLinkResponse): LinkItem {
  const destination = new URL(createdLink.originalUrl)
  return { id: createdLink.exactId ?? createdLink.id, title: destination.hostname, shortUrl: createdLink.shortUrl, destination: createdLink.originalUrl, createdAt: createdLink.createdAt, clicks: createdLink.totalClicks ?? 0, uniqueVisitors: createdLink.uniqueVisitors ?? 0 }
}

function ProfileAvatar({ name, picture }: { name: string; picture: string | null }) {
  return picture ? <img className="avatar avatar-large profile-picture" src={picture} alt="" referrerPolicy="no-referrer" /> : <div className="avatar avatar-large">{name.trim().charAt(0).toUpperCase()}</div>
}

function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ChartIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 19V5M4 19h16M8 16v-4M12 16V8M16 16v-7" /></svg> }
function UsersIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16 20v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1M9.5 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM17 11a3 3 0 1 0 0-6M21 20v-1a4 4 0 0 0-3-3.87" /></svg> }
