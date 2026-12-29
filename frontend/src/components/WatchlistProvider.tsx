import { useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { WatchlistContext } from '../hooks/watchlist'
import { useAuth } from '../hooks/auth'
import { accounts } from '../api/accounts'
import { ErrorState, Loading } from './UI'
export function WatchlistProvider({ children }: { children: ReactNode }) {
  const { session } = useAuth(), client = useQueryClient()
  const key = ['watchlists', session.user!.id] as const
  const query = useQuery({ queryKey: key, queryFn: ({ signal }) => accounts.lists(signal) })
  const [selected, select] = useState(0), [busy, setBusy] = useState(false), [error, setError] = useState<unknown>(null)
  const lock = useRef(false)
  if (query.isPending) return <Loading text="Loading your watchlists…"/>
  if (query.isError) return <ErrorState error={query.error} retry={() => void query.refetch()}/>
  const lists = query.data, current = lists.find(x => x.id === selected) ?? lists[0]
  if (!current) return <div className="state error">No watchlist available. Contact the administrator.</div>
  const run = async (fn: () => Promise<unknown>) => {
    if (lock.current) return
    lock.current = true; setBusy(true); setError(null)
    try { await fn(); await client.invalidateQueries({ queryKey: key }) } catch (e) { setError(e) }
    finally { lock.current = false; setBusy(false) }
  }
  return <WatchlistContext.Provider value={{ ids: current.stockIds, lists, selected: current.id, select, busy,
    toggle: id => { void run(() => accounts.setStock(current.id,id,!current.stockIds.includes(id))) },
    create: name => run(async () => { const list = await accounts.createList(name); select(list.id) }),
    rename: name => run(() => accounts.renameList(current.id,name)), remove: () => run(() => accounts.deleteList(current.id)),
  }}>{error != null && <div className="notice" role="alert"><ErrorState error={error}/><button className="button" onClick={() => setError(null)}>Dismiss</button></div>}{children}</WatchlistContext.Provider>
}
