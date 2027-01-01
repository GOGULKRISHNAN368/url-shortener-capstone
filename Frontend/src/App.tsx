import { PreviewPage } from './pages/PreviewPage'
import type { ReactNode } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext'
import { useAuth } from './context/useAuth'
import { DashboardPage } from './pages/DashboardPage'
import { WorkspacePage } from './pages/WorkspacePage'
import { MyLinksPage } from './pages/MyLinksPage'
import { AnalyticsPage } from './pages/AnalyticsPage'
import { AuthPage } from './pages/AuthPage'
import { LandingPage } from './pages/LandingPage'

function App() {
  return (
    <BrowserRouter><AuthProvider><Routes>
      <Route path="/" element={<PublicLandingRoute />} />
      <Route path="/preview/:code" element={<PreviewPage />} />
      <Route path="/auth" element={<AuthPage />} />
      <Route path="/dashboard/tools" element={<ProtectedRoute><WorkspacePage /></ProtectedRoute>} />
      <Route path="/dashboard/links" element={<ProtectedRoute><MyLinksPage /></ProtectedRoute>} />
      <Route path="/dashboard/analytics" element={<ProtectedRoute><AnalyticsPage /></ProtectedRoute>} />
      <Route path="/dashboard" element={<ProtectedRoute><DashboardPage /></ProtectedRoute>} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes></AuthProvider></BrowserRouter>
  )
}

function PublicLandingRoute() {
  const { user, isLoading, error, refresh } = useAuth()
  if (isLoading) return <SessionLoading />
  if (error && !user) return <SessionUnavailable error={error} onRetry={() => void refresh()} />
  return user ? <Navigate to="/dashboard" replace /> : <LandingPage />
}

function ProtectedRoute({ children }: { children: ReactNode }) {
  const { user, isLoading, error, refresh } = useAuth()
  if (isLoading) return <SessionLoading />
  if (error && !user) return <SessionUnavailable error={error} onRetry={() => void refresh()} />
  return user ? children : <Navigate to="/auth" replace />
}

function SessionLoading() {
  return <div className="route-loading">Restoring your Shortly session…</div>
}

function SessionUnavailable({ error, onRetry }: { error: string; onRetry: () => void }) {
  return <div className="route-loading"><p>{error}</p><button type="button" onClick={onRetry}>Retry</button></div>
}

export default App
