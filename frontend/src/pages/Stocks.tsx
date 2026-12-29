import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ChevronLeft, ChevronRight, Search } from 'lucide-react'
import { market } from '../api/market'
import { useAuth, usePreferences } from '../hooks/auth'
import { useWatchlist } from '../hooks/watchlist'
import { Empty, ErrorState, Loading, Panel } from '../components/UI'
import { StockTable } from '../components/StockTable'
const PAGE_SIZE = 25
export function Stocks({ watchlist = false }: { watchlist?: boolean }) {
  const {session}=useAuth(), preferences=usePreferences()
  const [params, setParams] = useSearchParams(), [exchange, setExchange] = useState(preferences.data?.defaultExchange ?? 'ALL' as string), [active, setActive] = useState('ALL'), [page, setPage] = useState(0)
  const search = params.get('q') ?? ''
  const { ids, lists, selected, select, create, rename, remove, busy } = useWatchlist()
  const [listName,setListName]=useState('')
  const query = useQuery({ queryKey: ['stocks'], queryFn: ({ signal }) => market.stocks(signal), enabled: session.marketAccess })
  const q = search.trim().toLowerCase()
  const filtered = (query.data ?? []).filter(s => (!watchlist || ids.includes(s.id)) && (exchange === 'ALL' || s.exchange === exchange) && (active === 'ALL' || s.active === (active === 'ACTIVE')) && `${s.symbol} ${s.companyName} ${s.sector ?? ''}`.toLowerCase().includes(q)).sort((a,b) => a.symbol.localeCompare(b.symbol) || a.exchange.localeCompare(b.exchange))
  const pages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE)), current = Math.min(page, pages - 1)
  return <><div className="page-heading"><div><span className="eyebrow">INSTRUMENT UNIVERSE</span><h1>{watchlist ? 'Watchlist' : 'Stock explorer'}</h1><p>{watchlist ? 'Private, server-side watchlists for your account.' : 'Search and filter instruments from your PostgreSQL stock master.'}</p></div></div>
    {watchlist && <Panel title="Manage watchlists" subtitle="Stars and signal monitor use the selected list."><div className="filters"><label>Selected list<select value={selected} disabled={busy} onChange={e=>{select(Number(e.target.value));setPage(0)}}>{lists.map(l=><option key={l.id} value={l.id}>{l.name} ({l.stockIds.length})</option>)}</select></label><label>List name<input className="account-input" value={listName} maxLength={80} onChange={e=>setListName(e.target.value)}/></label><button className="button" disabled={busy||!listName.trim()} onClick={()=>{void create(listName);setListName('')}}>New list</button><button className="button" disabled={busy||!listName.trim()} onClick={()=>{void rename(listName);setListName('')}}>Rename selected</button><button className="button" disabled={busy||lists.length<=1} onClick={()=>{if(window.confirm('Delete selected watchlist and its saved items?'))void remove()}}>Delete selected</button></div></Panel>}
    {!session.marketAccess ? <Panel title="Market data access"><p className="muted">Shared market data is disabled. You can manage your private lists, but stock details are not available.</p></Panel> : <Panel title={watchlist ? 'Saved stocks' : 'All instruments'} subtitle={`${filtered.length.toLocaleString('en-IN')} matching instruments`}>
      <div className="filters"><label className="search-field"><Search size={18}/><input aria-label="Filter stocks" placeholder="Symbol, company or sector" value={search} onChange={e => { setParams(e.target.value ? { q: e.target.value } : {}, { replace: true }); setPage(0) }}/></label><label>Exchange<select value={exchange} onChange={e => { setExchange(e.target.value); setPage(0) }}><option value="ALL">All</option><option>NSE</option><option>BSE</option></select></label><label>Status<select value={active} onChange={e => { setActive(e.target.value); setPage(0) }}><option value="ALL">All</option><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive</option></select></label></div>
      {query.isPending ? <Loading/> : query.isError ? <ErrorState error={query.error} retry={() => void query.refetch()}/> : filtered.length ? <><StockTable stocks={filtered.slice(current * PAGE_SIZE, (current + 1) * PAGE_SIZE)}/><div className="pagination"><span>{current * PAGE_SIZE + 1}–{Math.min((current + 1) * PAGE_SIZE, filtered.length)} of {filtered.length}</span><div><button className="icon-button" aria-label="Previous page" disabled={current === 0} onClick={() => setPage(current - 1)}><ChevronLeft size={18}/></button><span>Page {current + 1} / {pages}</span><button className="icon-button" aria-label="Next page" disabled={current + 1 >= pages} onClick={() => setPage(current + 1)}><ChevronRight size={18}/></button></div></div></> : <Empty text={watchlist ? 'No matching saved stocks. Star instruments in the explorer.' : 'No matching instruments.'}/>}
    </Panel>}</>
}
