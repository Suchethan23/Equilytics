import { createContext, useContext } from 'react'
import type { SavedList } from '../api/accounts'
export interface Watchlist { ids: number[]; toggle: (id: number) => void; lists: SavedList[]; selected: number; select: (id: number) => void; busy: boolean; create: (name: string) => Promise<void>; rename: (name: string) => Promise<void>; remove: () => Promise<void> }
export const WatchlistContext = createContext<Watchlist | null>(null)
export function useWatchlist(): Watchlist { const value = useContext(WatchlistContext); if (!value) throw new Error('Watchlist provider missing'); return value }
