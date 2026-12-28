import { useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { WatchlistContext } from '../hooks/watchlist'
const KEY = 'equilytics.watchlist.v1'
export function WatchlistProvider({ children }: { children: ReactNode }) {
  const [ids, setIds] = useState<number[]>(() => {
    try { const value: unknown = JSON.parse(localStorage.getItem(KEY) ?? '[]'); return Array.isArray(value) ? value.filter((id): id is number => Number.isSafeInteger(id) && id > 0) : [] } catch { return [] }
  })
  useEffect(() => { try { localStorage.setItem(KEY, JSON.stringify(ids)) } catch { /* storage may be blocked */ } }, [ids])
  return <WatchlistContext.Provider value={{ ids, toggle: id => setIds(old => old.includes(id) ? old.filter(x => x !== id) : [...old, id]) }}>{children}</WatchlistContext.Provider>
}
