import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import axios from 'axios'
import { setExpectedUser } from '../api/client'
import { accounts } from '../api/accounts'
import type { Session } from '../api/accounts'
import { AuthContext } from '../hooks/auth'
import { ErrorState, Loading } from './UI'
export function AuthProvider({ children }: { children: ReactNode }) {
  const client = useQueryClient(), [session, setSession] = useState<Session | null>(null), [error, setError] = useState<unknown>(null)
  const epoch = useRef(0), userId = useRef<number | null>(null)
  const clear = useCallback(() => {
    epoch.current++; userId.current = null; setExpectedUser(null); setError(null); void client.cancelQueries(); client.clear()
    setSession(old => ({ user: null, registrationEnabled: old?.registrationEnabled ?? false, marketAccess: false }))
  }, [client])
  const refresh = useCallback(async () => {
    const request = ++epoch.current
    try {
      const next = await accounts.session()
      if (request !== epoch.current) return
      if (userId.current !== (next.user?.id ?? null)) { await client.cancelQueries(); client.clear() }
      if (request !== epoch.current) return
      userId.current = next.user?.id ?? null; setExpectedUser(userId.current); setSession(next); setError(null)
    } catch (e) { if (request === epoch.current) { clear(); if (!axios.isAxiosError(e) || e.response?.status !== 401) setError(e) } }
  }, [client, clear])
  useEffect(() => { void refresh(); window.addEventListener('equilytics-session-expired', clear); return () => { epoch.current++; window.removeEventListener('equilytics-session-expired', clear) } }, [refresh, clear])
  // Recheck on focus; no idle polling that would keep sessions alive.
  useEffect(() => {
    if (!session?.user) return
    const check = () => { void refresh() }
    window.addEventListener('focus', check)
    return () => { window.removeEventListener('focus', check) }
  }, [session?.user?.id, refresh])
  if (error) return <ErrorState error={error} retry={() => { setError(null); void refresh() }}/>
  if (!session) return <Loading text="Checking secure session…"/>
  return <AuthContext.Provider value={{ session, refresh, clear,
    login: async (email, password) => { await accounts.login(email,password); clear(); await refresh() },
    logout: async () => { await accounts.logout(); clear() },
  }}>{children}</AuthContext.Provider>
}
