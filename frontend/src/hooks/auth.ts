import { createContext, useContext } from 'react'
import { useQuery } from '@tanstack/react-query'
import { accounts } from '../api/accounts'
import type { Session } from '../api/accounts'
export interface AuthState { session: Session; refresh: () => Promise<void>; login: (email: string, password: string) => Promise<void>; logout: () => Promise<void>; clear: () => void }
export const AuthContext = createContext<AuthState | null>(null)
export function useAuth() { const value = useContext(AuthContext); if (!value) throw new Error('Authentication provider missing'); return value }
export function usePreferences() {
  const { session } = useAuth()
  return useQuery({ queryKey: ['preferences', session.user?.id], queryFn: ({ signal }) => accounts.preferences(signal), enabled: !!session.user })
}
