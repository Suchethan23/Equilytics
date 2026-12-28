import { createContext, useContext } from 'react'
export interface Watchlist { ids: number[]; toggle: (id: number) => void }
export const WatchlistContext = createContext<Watchlist | null>(null)
export function useWatchlist(): Watchlist {
  const value = useContext(WatchlistContext)
  if (!value) throw new Error('Watchlist provider missing')
  return value
}
