import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/useAuth'
import './AuthPage.css'

export function AuthPage() {
  const { user, isLoading, error, login } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const [isStarting, setIsStarting] = useState(false)
  const params = new URLSearchParams(location.search)
  const authError = params.get('error') === 'google_auth_failed' ? 'Google sign-in was cancelled or could not be completed. Your URL is still saved.' : error

  useEffect(() => {
    if (!isLoading && user) navigate('/dashboard', { replace: true })
  }, [isLoading, navigate, user])

  function handleGoogleLogin() {
    setIsStarting(true)
    login()
  }

  return <main className="auth-page"><section className="auth-panel"><Link className="auth-brand" to="/"><span className="auth-brand-mark"><LinkIcon /></span><span>shortly<span>.</span></span></Link><div className="auth-copy"><span className="auth-eyebrow">WELCOME TO SHORTLY</span><h1>Create your account</h1><p>Shorten, share and understand every click.</p><button className="google-button" type="button" onClick={handleGoogleLogin} disabled={isStarting || isLoading}><GoogleIcon />{isStarting ? 'Connecting to Google…' : 'Continue with Google'}<ArrowIcon /></button>{authError && <p className="auth-error" role="alert">{authError}</p>}<p className="auth-legal">Google securely handles your identity. Shortly only stores the verified account details needed to protect your workspace.</p><Link className="auth-back" to="/">← Back to home</Link></div><div className="auth-footer-note"><span>Privacy Policy and Terms of Service will be added before production launch.</span></div></section><section className="auth-art-panel"><div className="auth-art-glow" /><div className="auth-art-copy"><span className="auth-eyebrow light">THE SHORTLY WORKSPACE</span><h2>Make every link<br /><em>mean more.</em></h2><p>Shorten links beautifully, keep your sharing organized, and see the signal behind every click.</p></div><div className="auth-link-card card-top"><span className="auth-card-icon"><LinkIcon /></span><div><small>SHORT LINK</small><b>shortly.to/launch</b></div><span className="card-check">✓</span></div><div className="auth-analytics-card"><div className="auth-chart-head"><span>Clicks over time</span><b>+24.8%</b></div><div className="auth-chart"><i /><i /><i /><i /><i /><i /></div><div className="auth-chart-foot"><span><b>5,842</b> total clicks</span><span><b>68%</b> mobile</span></div></div><div className="auth-link-card card-bottom"><span className="auth-bubble">↗</span><div><small>YOUR AUDIENCE</small><b>Understand every click</b></div></div><div className="auth-art-orbit orbit-left" /><div className="auth-art-orbit orbit-right" /></section></main>
}

function LinkIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 13a5 5 0 0 0 7.07.07l2-2a5 5 0 0 0-7.07-7.07l-1.15 1.15M14 11a5 5 0 0 0-7.07-.07l-2 2A5 5 0 0 0 12 20l1.15-1.15" /></svg> }
function GoogleIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path fill="#4285F4" d="M21.35 12.27c0-.72-.06-1.25-.2-1.81H12v3.43h5.36a4.58 4.58 0 0 1-1.99 3.01v2h3.23c1.89-1.74 2.75-4.3 2.75-6.63Z" /><path fill="#34A853" d="M12 21.5c2.7 0 4.96-.89 6.61-2.41l-3.23-2c-.89.6-2.02 1.02-3.38 1.02-2.6 0-4.8-1.76-5.59-4.12H3.07v2.06A9.98 9.98 0 0 0 12 21.5Z" /><path fill="#FBBC05" d="M6.41 13.99A6.01 6.01 0 0 1 6.09 12c0-.69.12-1.36.32-1.99V7.95H3.07A9.98 9.98 0 0 0 2 12c0 1.61.39 3.13 1.07 4.05l3.34-2.06Z" /><path fill="#EA4335" d="M12 5.88c1.48 0 2.8.51 3.84 1.5l2.88-2.88C16.95 2.9 14.7 2 12 2a9.98 9.98 0 0 0-8.93 5.95l3.34 2.06C7.2 7.64 9.4 5.88 12 5.88Z" /></svg> }
function ArrowIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6" /></svg> }
