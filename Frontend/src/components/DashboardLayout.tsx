import { useState, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import { Sidebar } from './Sidebar'
import './DashboardLayout.css'

export function DashboardLayout({ children }: { children: ReactNode }) {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const [mobileOpen, setMobileOpen] = useState(false)

  if (!user) return null

  async function handleLogout() {
    await logout()
    navigate('/', { replace: true })
  }

  return (
    <div className="app-shell">
      <Sidebar mobileOpen={mobileOpen} onNavigate={() => setMobileOpen(false)} />
      {mobileOpen && <button className="sidebar-backdrop" type="button" aria-label="Close navigation" onClick={() => setMobileOpen(false)} />}
      <main className="main-content">
        <header className="topbar">
          <button className="icon-button mobile-menu" type="button" aria-label="Open navigation" aria-expanded={mobileOpen} onClick={() => setMobileOpen((open) => !open)}><MenuIcon /></button>
          <div className="topbar-spacer" />
          <button className="topbar-profile" type="button" onClick={() => void handleLogout()} title="Log out"><ProfileAvatar name={user.name} picture={user.profilePicture} small /><div className="topbar-profile-copy"><strong>{user.name}</strong><span>{user.email}</span></div><ChevronDownIcon /></button>
        </header>
        <div className="content-wrap">{children}</div>
      </main>
    </div>
  )
}

function ProfileAvatar({ name, picture, small = false }: { name: string; picture: string | null; small?: boolean }) {
  return picture ? <img className={`avatar${small ? ' avatar-small' : ' avatar-large'} profile-picture`} src={picture} alt="" referrerPolicy="no-referrer" /> : <div className={`avatar${small ? ' avatar-small' : ' avatar-large'}`}>{name.trim().charAt(0).toUpperCase()}</div>
}

function MenuIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16" /></svg> }
function ChevronDownIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m6 9 6 6 6-6" /></svg> }
