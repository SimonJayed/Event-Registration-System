import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react'
import { ApiError, api } from '../api/client'
import type { StaffProfile } from '../api/types'
import { AuthContext, type AuthStatus } from './AuthContext'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [staff, setStaff] = useState<StaffProfile | null>(null)
  const [status, setStatus] = useState<AuthStatus>('idle')
  const sessionRequest = useRef<Promise<void> | null>(null)

  useEffect(() => {
    function handleSessionExpired() {
      setStaff(null)
      setStatus('anonymous')
    }

    window.addEventListener('eventdesk:session-expired', handleSessionExpired)
    return () =>
      window.removeEventListener('eventdesk:session-expired', handleSessionExpired)
  }, [])

  const ensureSession = useCallback(
    async (retry = false) => {
      if (!retry && (status === 'authenticated' || status === 'anonymous')) return
      if (sessionRequest.current) return sessionRequest.current

      setStatus('checking')
      sessionRequest.current = api.auth
        .me()
        .then((profile) => {
          setStaff(profile)
          setStatus('authenticated')
        })
        .catch((error: unknown) => {
          if (error instanceof ApiError && error.status === 401) {
            setStaff(null)
            setStatus('anonymous')
            return
          }
          setStatus('error')
          throw error
        })
        .finally(() => {
          sessionRequest.current = null
        })

      return sessionRequest.current
    },
    [status],
  )

  const signIn = useCallback(async (username: string, password: string) => {
    setStatus('checking')
    try {
      const profile = await api.auth.login({ username, password })
      setStaff(profile)
      setStatus('authenticated')
    } catch (error) {
      setStaff(null)
      setStatus('anonymous')
      throw error
    }
  }, [])

  const signOut = useCallback(async () => {
    await api.auth.logout()
    setStaff(null)
    setStatus('anonymous')
  }, [])

  return (
    <AuthContext.Provider value={{ staff, status, ensureSession, signIn, signOut }}>
      {children}
    </AuthContext.Provider>
  )
}
