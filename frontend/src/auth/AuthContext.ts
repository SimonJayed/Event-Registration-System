import { createContext } from 'react'
import type { StaffProfile } from '../api/types'

export type AuthStatus = 'idle' | 'checking' | 'authenticated' | 'anonymous' | 'error'

export interface AuthContextValue {
  staff: StaffProfile | null
  status: AuthStatus
  ensureSession: (retry?: boolean) => Promise<void>
  signIn: (username: string, password: string) => Promise<void>
  signOut: () => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
