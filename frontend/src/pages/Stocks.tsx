import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ChevronLeft, ChevronRight, Search } from 'lucide-react'
import { market } from '../api/market'
import { useWatchlist } from '../hooks/watchlist'
import { Empty, ErrorState, Loading, Panel } from '../components/UI'
import { StockTable } from '../components/StockTable'
const PAGE_SIZE = 25
export function Stocks({ watchlist = false }: { watchlist?: boolean }) {
  const [params, setParams] = useSearchParams(), [exchange, setExchange] = useState('ALL'), [active, setActive] = useState('ALL'), [page, setPage] = useState(0)
  const search = params.get('q') ?? ''
  const { ids } = useWatchlist()
  const query = useQuery({ queryKey: ['stocks'], queryFn: ({ signal }) => market.stocks(signal) })
  const q = search.trim().toLowerCase()
  const filtered = (query.data ?? []).filter(s => (!watchlist || ids.includes(s.id)) && (exchange === 'ALL' || s.exchange === exchange) && (active === 'ALL' || s.active === (active === 'ACTIVE')) && `${s.symbol} ${s.companyName} ${s.sector ?? ''}`.toLowerCase().includes(q)).sort((a,b) => a.symbol.localeCompare(b.symbol) || a.exchange.localeCompare(b.exchange))
  const pages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE)), current = Math.min(page, pages - 1)
  return <><div className="page-heading"><div><span className="eyebrow">INSTRUMENT UNIVERSE</span><h1>{watchlist ? 'Watchlist' : 'Stock explorer'}</h1><p>{watchlist ? 'Saved locally in this browser; not synced to a user account.' : 'Search and filter instruments from your PostgreSQL stock master.'}</p></div></div>
    <Panel title={watchlist ? 'Saved stocks' : 'All instruments'} subtitle={`${filtered.length.toLocaleString('en-IN')} matching instruments`}>
      <div className="filters"><label className="search-field"><Search size={18}/><input aria-label="Filter stocks" placeholder="Symbol, company or sector" value={search} onChange={e => { setParams(e.target.value ? { q: e.target.value } : {}, { replace: true }); setPage(0) }}/></label><label>Exchange<select value={exchange} onChange={e => { setExchange(e.target.value); setPage(0) }}><option value="ALL">All</option><option>NSE</option><option>BSE</option></select></label><label>Status<select value={active} onChange={e => { setActive(e.target.value); setPage(0) }}><option value="ALL">All</option><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive</option></select></label></div>
      {query.isPending ? <Loading/> : query.isError ? <ErrorState error={query.error} retry={() => void query.refetch()}/> : filtered.length ? <><StockTable stocks={filtered.slice(current * PAGE_SIZE, (current + 1) * PAGE_SIZE)}/><div className="pagination"><span>{current * PAGE_SIZE + 1}–{Math.min((current + 1) * PAGE_SIZE, filtered.length)} of {filtered.length}</span><div><button className="icon-button" aria-label="Previous page" disabled={current === 0} onClick={() => setPage(current - 1)}><ChevronLeft size={18}/></button><span>Page {current + 1} / {pages}</span><button className="icon-button" aria-label="Next page" disabled={current + 1 >= pages} onClick={() => setPage(current + 1)}><ChevronRight size={18}/></button></div></div></> : <Empty text={watchlist ? 'No matching saved stocks. Star instruments in the explorer.' : 'No matching instruments.'}/>}
    </Panel></>
}
