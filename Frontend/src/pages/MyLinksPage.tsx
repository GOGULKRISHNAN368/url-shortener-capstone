import { useState } from 'react'
import { CreateLinkForm } from '../components/CreateLinkForm'
import { DashboardLayout } from '../components/DashboardLayout'
import { LinkCard } from '../components/LinkCard'
import { listLinks, type CreateLinkResponse } from '../api/links'
import type { LinkItem } from '../data/links'
import { useVisiblePolling } from '../utils/useVisiblePolling'
import './MyLinksPage.css'

type SortOption = 'newest' | 'oldest'

export function MyLinksPage() {
  const [links, setLinks] = useState<LinkItem[]>([])
  const [newlyCreated, setNewlyCreated] = useState<LinkItem | null>(null)
  const [totalLinks, setTotalLinks] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [page, setPage] = useState(0)
  const [search, setSearch] = useState('')
  const [sort, setSort] = useState<SortOption>('newest')
  const [isCreateOpen, setIsCreateOpen] = useState(false)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [reloadKey, setReloadKey] = useState(0)

  useVisiblePolling(async (signal) => {
    try {
      const response = await listLinks({ page, size: 10, search, sort }, signal)
      if (signal.aborted) return
      setLinks(response.content.map(toLinkItem))
      setTotalLinks(response.totalElements)
      setTotalPages(response.totalPages)
      setNewlyCreated(null)
      setError(null)
    } catch (loadError) {
      if (!signal.aborted) setError(loadError instanceof Error ? loadError.message : 'Could not load your links')
    } finally {
      if (!signal.aborted) setIsLoading(false)
    }
  }, { queryKey: JSON.stringify([page, reloadKey, search, sort]), delay: 250 })

  function handleCreated(createdLink: CreateLinkResponse) {
    setNewlyCreated(toLinkItem(createdLink))
    setIsCreateOpen(false)
    setPage(0)
    setReloadKey((key) => key + 1)
  }

  const visibleLinks = newlyCreated && page === 0 && !search && sort === 'newest'
    ? [newlyCreated, ...links.filter((link) => link.id !== newlyCreated.id)]
    : links

  return (
    <DashboardLayout>
      <section className="page-heading" aria-labelledby="my-links-heading">
        <div><p className="eyebrow">Workspace library</p><h1 id="my-links-heading">My links</h1><p>Search, organize and share every link in your Shortly workspace.</p></div>
        <button className="primary-button" type="button" onClick={() => setIsCreateOpen((open) => !open)} aria-expanded={isCreateOpen}>{isCreateOpen ? 'Close' : 'Create link'} <span aria-hidden="true">＋</span></button>
      </section>
      {isCreateOpen && <section className="create-link-panel" aria-label="Create a link"><CreateLinkForm onCreated={handleCreated} /></section>}
      <section className="links-section my-links-section" aria-labelledby="my-links-list-heading">
        <div className="my-links-toolbar">
          <div><h2 id="my-links-list-heading">All links</h2><span>{totalLinks} total links</span></div>
          <div className="my-links-controls">
            <label className="search-field"><SearchIcon /><span className="sr-only">Search links</span><input type="search" value={search} onChange={(event) => { setSearch(event.target.value); setPage(0) }} placeholder="Search URLs or short codes" /></label>
            <label className="sort-field"><span>Sort by</span><select value={sort} onChange={(event) => { setSort(event.target.value as SortOption); setPage(0) }} aria-label="Sort links"><option value="newest">Newest first</option><option value="oldest">Oldest first</option></select><ChevronIcon /></label>
          </div>
        </div>
        {error && <div className="inline-error" role="alert"><span>{error}</span><button type="button" onClick={() => setReloadKey((key) => key + 1)}>Retry</button></div>}
        {isLoading ? <div className="links-state" role="status">Loading your links…</div> : !error && visibleLinks.length === 0 ? <div className="links-state"><strong>{search ? 'No matching links' : 'No links yet'}</strong><span>{search ? 'Try another search term.' : 'Create your first short link to see it here.'}</span></div> : <div className="links-list">{visibleLinks.map((link) => <LinkCard key={link.id} link={link} />)}</div>}
        {!isLoading && !error && totalPages > 1 && <nav className="pagination" aria-label="Links pagination"><button type="button" onClick={() => setPage((current) => Math.max(0, current - 1))} disabled={page === 0}>Previous</button><span>Page {page + 1} of {totalPages}</span><button type="button" onClick={() => setPage((current) => Math.min(totalPages - 1, current + 1))} disabled={page >= totalPages - 1}>Next</button></nav>}
      </section>
    </DashboardLayout>
  )
}

function toLinkItem(link: CreateLinkResponse): LinkItem {
  return { id: link.exactId ?? link.id, title: new URL(link.originalUrl).hostname, shortUrl: link.shortUrl, destination: link.originalUrl, createdAt: link.createdAt, clicks: link.totalClicks ?? 0, uniqueVisitors: link.uniqueVisitors ?? 0 }
}

function SearchIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8" /><path d="m16 16 5 5" /></svg> }
function ChevronIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m7 10 5 5 5-5" /></svg> }
