import { NavLink } from 'react-router-dom'
import './Sidebar.css'

const navigationItems = [
  { label: 'Overview', icon: GridIcon, path: '/dashboard' },
  { label: 'My links', icon: LinkIcon, path: '/dashboard/links' },
  { label: 'Tools & settings', icon: SettingsIcon, path: '/dashboard/tools' },
  { label: 'Analytics', icon: ChartIcon, path: '/dashboard/analytics' },
]

const secondaryItems = [

  { label: 'Help center', icon: HelpIcon },
]

export function Sidebar({ mobileOpen = false, onNavigate }: { mobileOpen?: boolean; onNavigate?: () => void }) {
  return (
    <aside className={`sidebar${mobileOpen ? ' sidebar-open' : ''}`}>
      <div className="brand"><div className="brand-mark"><LinkIcon /></div><span>short<span>ly</span></span></div>
      <nav className="sidebar-nav" aria-label="Main navigation">
        <p className="nav-label">Workspace</p>
        {navigationItems.map(({ label, icon: Icon, path }) => <NavLink className={({ isActive }) => `nav-item${isActive ? ' active' : ''}`} key={label} to={path} end={path === '/dashboard'} onClick={onNavigate}><Icon /><span>{label}</span></NavLink>)}
        <p className="nav-label nav-label-secondary">Support</p>
        {secondaryItems.map(({ label, icon: Icon }) => <NavLink className="nav-item help-link" to="/dashboard/tools#help" onClick={onNavigate} key={label}><Icon /><span>{label}</span></NavLink>)}
      </nav>
    </aside>
  )
}

function GridIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="4" y="4" width="6" height="6" rx="1" /><rect x="14" y="4" width="6" height="6" rx="1" /><rect x="4" y="14" width="6" height="6" rx="1" /><rect x="14" y="14" width="6" height="6" rx="1" /></svg> }
function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ChartIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 19V5M4 19h16M8 16v-4M12 16V8M16 16v-7" /></svg> }
function SettingsIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="3" /><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.9l.1.1-1.4 1.4-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.5v.2h-2v-.2a1.7 1.7 0 0 0-1-1.5 1.7 1.7 0 0 0-1.9.3l-.1.1L9 17l.1-.1A1.7 1.7 0 0 0 9.4 15a1.7 1.7 0 0 0-1.5-1H7.7v-2h.2a1.7 1.7 0 0 0 1.5-1A1.7 1.7 0 0 0 9.1 9L9 8.9l1.4-1.4.1.1a1.7 1.7 0 0 0 1.9.3 1.7 1.7 0 0 0 1-1.5v-.2h2v.2a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.9-.3l.1-.1 1.4 1.4-.1.1a1.7 1.7 0 0 0-.3 1.9 1.7 1.7 0 0 0 1.5 1h.2v2h-.2a1.7 1.7 0 0 0-1.5 1Z" /></svg> }
function HelpIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /><path d="M9.5 9a2.5 2.5 0 1 1 4.2 1.8c-1 .8-1.7 1.2-1.7 2.7M12 17h.01" /></svg> }
