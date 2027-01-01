import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { getCurrentUser, logout as logoutApi, notifyLoggedOut, refreshSession, subscribeToAuthEvents, type AuthUser } from '../api/auth'
import { apiUrl } from '../api/client'
import { AuthContext } from './authContextValue'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  async function refresh() {
    setIsLoading(true)
    try {
      const currentUser = await getCurrentUser()
      if (currentUser) {
        setUser(currentUser)
      } else if (await refreshSession()) {
        setUser(await getCurrentUser())
      } else {
        setUser(null)
      }
      setError(null)
    } catch (refreshError) {
      setError(refreshError instanceof Error ? refreshError.message : 'Could not restore your Shortly session')
    } finally {
      setIsLoading(false)
    }
  }

  useEffect(() => {
    const timer = window.setTimeout(() => { void refresh() }, 0)
    const unsubscribe = subscribeToAuthEvents((event) => {
      if (event.type === 'logged-out') {
        setUser(null)
        setError(null)
      } else {
        void getCurrentUser().then((currentUser) => setUser(currentUser)).catch(() => undefined)
      }
    })
    return () => {
      window.clearTimeout(timer)
      unsubscribe()
    }
  }, [])

  function login() {
    window.location.assign(apiUrl('/oauth2/authorization/google'))
  }

  async function logout() {
    try {
      await logoutApi()
      setError(null)
    } catch (logoutError) {
      setError(logoutError instanceof Error ? logoutError.message : 'Could not log out')
      throw logoutError
    } finally {
      setUser(null)
      notifyLoggedOut()
    }
  }

  const value = useMemo(() => ({ user, isLoading, error, login, logout, refresh }), [user, isLoading, error])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
