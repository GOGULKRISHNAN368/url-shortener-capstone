import './App.css'
import { LinkCard } from './components/LinkCard'
import { LinksToolbar } from './components/LinksToolbar'
import { Sidebar } from './components/Sidebar'
import { links } from './data/links'

function App() {
  return (
    <div className="app-shell">
      <Sidebar />
      <main className="main-content">
        <header className="topbar">
          <button className="icon-button mobile-menu" type="button" aria-label="Open navigation"><MenuIcon /></button>
          <div className="topbar-spacer" />
          <button className="notification-button" type="button" aria-label="View notifications"><BellIcon /><span className="notification-dot" /></button>
          <div className="topbar-profile">
            <div className="avatar avatar-small">G</div>
            <div className="topbar-profile-copy"><strong>Gogul</strong><span>Free plan</span></div>
            <ChevronDownIcon />
          </div>
        </header>

        <div className="content-wrap">
          <section className="profile-header" aria-labelledby="welcome-heading">
            <div className="avatar avatar-large">G</div>
            <div className="profile-copy">
              <p className="eyebrow">Personal workspace</p>
              <h1 id="welcome-heading">Good morning, Gogul <span aria-hidden="true">👋</span></h1>
              <p>Keep your favorite links organized and ready to share.</p>
            </div>
            <button className="primary-button" type="button"><PlusIcon />Create link</button>
          </section>

          <section className="stats-grid" aria-label="Link overview">
            <div className="stat-card"><div className="stat-icon purple"><LinkIcon /></div><div><span>Total links</span><strong>12</strong></div><span className="stat-change positive">+2 this month</span></div>
            <div className="stat-card"><div className="stat-icon blue"><ChartIcon /></div><div><span>Total clicks</span><strong>2,841</strong></div><span className="stat-change positive">+18.4%</span></div>
            <div className="stat-card"><div className="stat-icon green"><UsersIcon /></div><div><span>Link visitors</span><strong>1,204</strong></div><span className="stat-change positive">+8.2%</span></div>
          </section>

          <section className="links-section" aria-labelledby="links-heading">
            <LinksToolbar />
            <div className="links-list">{links.map((link) => <LinkCard key={link.id} link={link} />)}</div>
          </section>
        </div>
      </main>
    </div>
  )
}

function MenuIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16" /></svg> }
function BellIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" /></svg> }
function ChevronDownIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m6 9 6 6 6-6" /></svg> }
function PlusIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg> }
function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ChartIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 19V5M4 19h16M8 16v-4M12 16V8M16 16v-7" /></svg> }
function UsersIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16 20v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1M9.5 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM17 11a3 3 0 0 0 0-6M21 20v-1a4 4 0 0 0-3-3.87" /></svg> }

export default App
