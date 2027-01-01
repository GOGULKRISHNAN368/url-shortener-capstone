import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../../context/useAuth'

interface LandingNavbarProps { onGetStarted: () => void }

export function LandingNavbar({ onGetStarted }: LandingNavbarProps) {
  const { user } = useAuth()
  const [menuOpen, setMenuOpen] = useState(false)
  const [productsOpen, setProductsOpen] = useState(false)

  function closeMenu() { setMenuOpen(false); setProductsOpen(false) }

  return (
    <header className="landing-nav-wrap">
      <nav className="landing-nav" aria-label="Primary navigation">
        <a className="landing-brand" href="#top" onClick={closeMenu} aria-label="Shortly home"><span className="brand-symbol"><LinkIcon /></span><span>shortly<span className="brand-dot">.</span></span></a>
        <button className="mobile-nav-toggle" type="button" aria-expanded={menuOpen} aria-label={menuOpen ? 'Close menu' : 'Open menu'} onClick={() => setMenuOpen((open) => !open)}><MenuIcon /></button>
        <div className={`landing-nav-links${menuOpen ? ' is-open' : ''}`}>
          <div className="nav-dropdown">
            <button className="nav-link nav-dropdown-trigger" type="button" aria-expanded={productsOpen} onClick={() => setProductsOpen((open) => !open)}>Products<ChevronIcon /></button>
            {productsOpen && <div className="nav-dropdown-menu"><a href="#features" onClick={closeMenu}><span>✦</span> Link shortener</a><a href="#analytics" onClick={closeMenu}><span>◒</span> Analytics preview</a><a href="#security" onClick={closeMenu}><span>◇</span> Link safety</a></div>}
          </div>
          <a className="nav-link" href="#features" onClick={closeMenu}>Features</a>
          <a className="nav-link" href="#use-cases" onClick={closeMenu}>Solutions</a>
          <a className="nav-link" href="#how-it-works" onClick={closeMenu}>How it works</a>
          <a className="nav-link" href="#faq" onClick={closeMenu}>FAQ</a>
          <div className="nav-actions">{user ? <Link className="nav-dashboard-link" to="/dashboard" onClick={closeMenu}>Open dashboard</Link> : <Link className="nav-dashboard-link" to="/auth" onClick={closeMenu}>Log in</Link>}<button className="nav-cta" type="button" onClick={() => { closeMenu(); onGetStarted() }}>Get started <ArrowIcon /></button></div>
        </div>
      </nav>
    </header>
  )
}

function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function ChevronIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m7 10 5 5 5-5" /></svg> }
function ArrowIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6" /></svg> }
function MenuIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16" /></svg> }
