import { useEffect, useMemo, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Bar, BarChart, CartesianGrid, Cell, Legend, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { AnalyticsSessionExpiredError, exportAnalytics, getAnalyticsBreakdown, getAnalyticsOverview, getAnalyticsTimeline, getTopLinkAnalytics, type AnalyticsBreakdown, type AnalyticsOverview, type AnalyticsPoint, type TopLinkAnalytics } from '../api/analytics'
import { DashboardLayout } from '../components/DashboardLayout'
import { useAuth } from '../context/useAuth'
import './AnalyticsPage.css'

const COLORS = ['#5145cd', '#49a67f', '#4b91d1', '#e7a247', '#b45cd3', '#8b92a2']

export function AnalyticsPage() {
  const { refresh: restoreSession } = useAuth()
  const [searchParams] = useSearchParams()
  const [days, setDays] = useState(30)
  const [selectedLink, setSelectedLink] = useState<string | undefined>(() => searchParams.get('linkId')?.match(/^[1-9]\d{0,18}$/)?.[0])
  const [overview, setOverview] = useState<AnalyticsOverview | null>(null)
  const [timeline, setTimeline] = useState<AnalyticsPoint[]>([])
  const [devices, setDevices] = useState<AnalyticsBreakdown[]>([])
  const [browsers, setBrowsers] = useState<AnalyticsBreakdown[]>([])
  const [operatingSystems, setOperatingSystems] = useState<AnalyticsBreakdown[]>([])
  const [locations, setLocations] = useState<AnalyticsBreakdown[]>([])
  const [referrers, setReferrers] = useState<AnalyticsBreakdown[]>([])
  const [models,setModels]=useState<AnalyticsBreakdown[]>([])
  const [sources,setSources]=useState<AnalyticsBreakdown[]>([])
  const [category, setCategory] = useState<AnalyticsBreakdown[]>([])
  const [reasons, setReasons] = useState<AnalyticsBreakdown[]>([])
  const [missingEvidence, setMissingEvidence] = useState(false)
  const [series, setSeries] = useState('all')
  const [trafficTypes, setTrafficTypes] = useState<AnalyticsBreakdown[]>([])
  const [topLinks, setTopLinks] = useState<TopLinkAnalytics[]>([])
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [autoRefresh, setAutoRefresh] = useState(true)
  const refreshRequest = useRef<() => void>(() => {})

  const range = useMemo(() => dateRange(days), [days])

  useEffect(() => {
    let active = true
    let inFlight: AbortController | undefined
    let interval: number | undefined
    let resumePending = false
    const load = async () => {
      if (!active || document.hidden || inFlight) return
      const controller = new AbortController()
      inFlight = controller
      const { signal } = controller
      const optionalEvidence = (error: unknown) => {
        if (error instanceof AnalyticsSessionExpiredError || signal.aborted) throw error
        return null
      }
      const requests = [
        getAnalyticsOverview(range.from, range.to, selectedLink, signal),
        getAnalyticsTimeline(range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('devices', range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('browsers', range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('operating-systems', range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('locations', range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('referrers', range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('traffic-types', range.from, range.to, selectedLink, signal),
        getTopLinkAnalytics(range.from, range.to, signal),
        getAnalyticsBreakdown('models', range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('sources', range.from, range.to, selectedLink, signal),
        getAnalyticsBreakdown('bot-categories', range.from, range.to, selectedLink, signal).catch(optionalEvidence),
        getAnalyticsBreakdown('bot-reasons', range.from, range.to, selectedLink, signal).catch(optionalEvidence),
      ] as const
      try {
        const [nextOverview, nextTimeline, nextDevices, nextBrowsers, nextOperatingSystems, nextLocations, nextReferrers, nextTrafficTypes, nextTopLinks, nextModels, nextSources, nextCategory, nextReasons] = await Promise.all(requests)
        if (!active || signal.aborted) return
        setError(null)
        setOverview(nextOverview); setTimeline(nextTimeline); setDevices(nextDevices); setBrowsers(nextBrowsers)
        setOperatingSystems(nextOperatingSystems); setLocations(nextLocations); setReferrers(nextReferrers); setTrafficTypes(nextTrafficTypes); setTopLinks(nextTopLinks); setCategory(nextCategory ?? []); setReasons(nextReasons ?? [])
        setModels(nextModels); setSources(nextSources)
        setMissingEvidence(nextCategory === null || nextReasons === null)
      } catch (loadError) {
        if (!active || signal.aborted) return
        controller.abort()
        if (loadError instanceof AnalyticsSessionExpiredError) {
          active = false
          setAutoRefresh(false)
          void restoreSession()
        }
        setError(loadError instanceof Error ? loadError.message : 'Could not load analytics')
      } finally {
        await Promise.allSettled(requests)
        inFlight = undefined
        if (active) {
          setIsLoading(false)
          if (resumePending) {
            resumePending = false
            void load()
          }
        }
      }
    }
    const updateVisibility = () => {
      window.clearInterval(interval)
      if (document.hidden) {
        resumePending = false
        inFlight?.abort()
        return
      }
      if (inFlight?.signal.aborted) resumePending = true
      else void load()
      if (autoRefresh) interval = window.setInterval(() => { void load() }, 30_000)
    }
    refreshRequest.current = () => { void load() }
    document.addEventListener('visibilitychange', updateVisibility)
    const timer = window.setTimeout(() => {
      setIsLoading(true)
      updateVisibility()
    }, 0)
    return () => {
      active = false
      inFlight?.abort()
      refreshRequest.current = () => {}
      window.clearTimeout(timer)
      window.clearInterval(interval)
      document.removeEventListener('visibilitychange', updateVisibility)
    }
  }, [range.from, range.to, selectedLink, restoreSession, autoRefresh])

  async function handleExport() {
    try {
      const blob = await exportAnalytics(range.from, range.to, selectedLink)
      const url = URL.createObjectURL(blob)
      const anchor = document.createElement('a'); anchor.href = url; anchor.download = 'shortly-analytics.csv'; anchor.click(); URL.revokeObjectURL(url)
    } catch (exportError) {
      setError(exportError instanceof Error ? exportError.message : 'Could not export analytics')
    }
  }

  return (
    <DashboardLayout>
      <section className="analytics-heading"><div><p className="eyebrow">Workspace insights</p><h1>Analytics</h1><p>Understand how your links are being used. Visitor counts are estimated.</p></div><div className="analytics-heading-actions"><button className="secondary-button" type="button" onClick={() => void handleExport()}>Export CSV</button><label className="refresh-toggle"><input type="checkbox" checked={autoRefresh} onChange={(event) => setAutoRefresh(event.target.checked)} /> Auto-refresh</label></div></section>
      <section className="analytics-filters" aria-label="Analytics filters"><label>Range<select value={days} onChange={(event) => setDays(Number(event.target.value))}><option value="7">Last 7 days</option><option value="30">Last 30 days</option><option value="90">Last 90 days</option></select></label><label>Link<select value={selectedLink ?? ''} onChange={(event) => setSelectedLink(event.target.value || undefined)}><option value="">All links</option>{topLinks.map((link) => <option key={(link.exactId ?? String(link.linkId))} value={(link.exactId ?? String(link.linkId))}>{link.shortCode} · {host(link.originalUrl)}</option>)}</select></label><span>UTC · {range.from} to {range.to}</span></section>
      {error && <div className="analytics-error" role="alert"><span>{error}</span><button type="button" onClick={() => refreshRequest.current()}>Retry</button></div>}
      {isLoading ? <div className="analytics-state" role="status">Loading analytics…</div> : overview && <>
        <section className="analytics-stat-grid" aria-label="Analytics overview"><Metric label="Total clicks" value={overview.totalClicks} /><Metric label="Likely human clicks" value={overview.likelyHumanClicks} note="Heuristic classification" /><Metric label="Estimated visitors" value={overview.estimatedUniqueVisitors} note={overview.returningVisitors == null ? "Distinct privacy identifier" : `${overview.returningVisitors.toLocaleString()} with multiple clicks in this range`} /><Metric label="Bot clicks" value={overview.botRequests} note={overview.totalClicks ? (100 * overview.botRequests / overview.totalClicks).toFixed(1) + '% of clicks' : 'No clicks'} /><Metric label="Legacy suspicious" note="Included in unknown" value={overview.suspiciousTraffic} /><Metric label="Unknown" value={overview.unknownTraffic} /></section>
        {overview.totalClicks === 0 ? <div className="analytics-state analytics-empty"><strong>No clicks in this range</strong><span>Analytics will appear after someone follows one of your short links.</span></div> : <>
          <section className="analytics-panel analytics-wide"><div className="panel-heading"><div><h2>Click trends</h2><label>Show traffic <select value={series} onChange={e => setSeries(e.target.value)}><option value="all">All</option><option value="likelyHuman">Likely human</option><option value="bot">Bot</option><option value="unknown">Unknown</option></select></label><span>Successful redirect requests over time</span></div></div><ResponsiveContainer width="100%" height={270}><LineChart data={timeline} margin={{ top: 8, right: 12, left: -15, bottom: 5 }}><CartesianGrid stroke="#eeeef5" vertical={false} /><XAxis dataKey="bucket" tickFormatter={formatBucket} tick={{ fontSize: 12, fill: '#9299a8' }} /><YAxis allowDecimals={false} tick={{ fontSize: 10, fill: '#9299a8' }} /><Tooltip /><Legend /><Line hide={series !== 'all' && series !== 'total'} type="monotone" dataKey="total" name="Total" stroke="#5145cd" strokeWidth={2.5} dot={false} /><Line hide={series !== 'all' && series !== 'likelyHuman'} type="monotone" dataKey="likelyHuman" name="Likely human" stroke="#49a67f" strokeWidth={2} dot={false} /><Line hide={series !== 'all' && series !== 'bot'} type="monotone" dataKey="bot" name="Bot" stroke="#e7a247" strokeWidth={2} dot={false} /><Line hide={series !== 'all' && series !== 'unknown'} type="monotone" dataKey="unknown" name="Unknown" stroke="#596578" dot={false} strokeWidth={2} /></LineChart></ResponsiveContainer></section>
          <div className="analytics-chart-grid"><BreakdownPanel title="Devices" data={devices} /><BreakdownPanel title="Device models" data={models} /><BreakdownPanel title="Traffic sources" data={sources} /><BreakdownPanel title="Traffic types" data={trafficTypes} pie /><BreakdownPanel title="Browsers" data={browsers} /><BreakdownPanel title="Operating systems" data={operatingSystems} /><BreakdownPanel title="Locations" data={locations} /><BreakdownPanel title="Referrers" data={referrers} /></div>
          {overview.botRequests > 0 && <div className="analytics-chart-grid">
            {[{title: 'Bot categories', rows: category}, {title: 'Bot evidence', rows: reasons}].map(({title, rows}) =>
              <section key={title} className="analytics-panel"><h2>{title}</h2>
                <p>Heuristic signals · identities are unverified</p>
                {missingEvidence && !rows.length && <p>Breakdown temporarily unavailable</p>}
                {rows.slice(0, 6).map(row => <p key={row.label}><strong>{row.count.toLocaleString()}</strong> · {row.label}</p>)}
              </section>)}
          </div>}
          <section className="analytics-panel"><div className="panel-heading"><div><h2>Top links</h2><span>Real click totals for this range</span></div></div><div className="top-links-table"><div className="top-links-row top-links-header"><span>Short link</span><span>Clicks</span><span>Visitors</span></div>{topLinks.slice(0, 10).map((link) => <div className="top-links-row" key={(link.exactId ?? String(link.linkId))}><span><strong>{link.shortCode}</strong><small>{host(link.originalUrl)}</small></span><b>{link.totalClicks.toLocaleString()}</b><b>{link.uniqueVisitors.toLocaleString()}</b></div>)}</div></section>
        </>}
      </>}
    </DashboardLayout>
  )
}

function Metric({ label, value, note }: { label: string; value: number; note?: string }) { return <div className="analytics-stat"><span>{label}</span><strong>{value.toLocaleString()}</strong><small>{note ?? ' '}</small></div> }
function BreakdownPanel({ title, data, pie = false }: { title: string; data: AnalyticsBreakdown[]; pie?: boolean }) { return <section className="analytics-panel breakdown-panel"><div className="panel-heading"><div><h2>{title}</h2><span>Detected from click events</span></div></div>{data.length === 0 ? <div className="small-empty">No activity for this filter</div> : pie ? <ResponsiveContainer width="100%" height={220}><PieChart><Pie data={data} dataKey="count" nameKey="label" cx="50%" cy="50%" innerRadius={44} outerRadius={68} label={({ name }) => name}>{data.map((item, index) => <Cell key={item.label} fill={COLORS[index % COLORS.length]} />)}</Pie><Tooltip /></PieChart></ResponsiveContainer> : <ResponsiveContainer width="100%" height={220}><BarChart data={data.slice(0, 6)} layout="vertical" margin={{ left: 12, right: 12 }}><XAxis type="number" allowDecimals={false} hide /><YAxis dataKey="label" type="category" width={90} tick={{ fontSize: 12, fill: '#505e72' }} /><Tooltip /><Bar maxBarSize={22} dataKey="count" fill="#5145cd" radius={[0, 4, 4, 0]} /></BarChart></ResponsiveContainer>}</section> }
function dateRange(days: number) { const end = new Date(); const from = new Date(end); from.setUTCDate(from.getUTCDate() - days + 1); return { from: from.toISOString().slice(0, 10), to: end.toISOString().slice(0, 10) } }
function formatBucket(value: string) { return value.length > 10 ? value.slice(5, 10) : value }
function host(value: string) { try { return new URL(value).hostname } catch { return value } }
