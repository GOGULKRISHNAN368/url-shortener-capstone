import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { getCurrentUser, logout as logoutApi, type AuthUser } from '../api/auth'
import { apiUrl } from '../api/client'
import { AuthContext } from './authContextValue'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  async function refresh() {
    setIsLoading(true)
    try {
      setUser(await getCurrentUser())
      setError(null)
    } catch (refreshError) {
      setUser(null)
      setError(refreshError instanceof Error ? refreshError.message : 'Could not restore your Shortly session')
    } finally {
      setIsLoading(false)
    }
  }

  useEffect(() => {
    const timer = window.setTimeout(() => { void refresh() }, 0)
    return () => window.clearTimeout(timer)
  }, [])

  function login() {
    window.location.assign(apiUrl('/oauth2/authorization/google'))
  }

  async function logout() {
    await logoutApi()
    setUser(null)
    setError(null)
  }

  const value = useMemo(() => ({ user, isLoading, error, login, logout, refresh }), [user, isLoading, error])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
