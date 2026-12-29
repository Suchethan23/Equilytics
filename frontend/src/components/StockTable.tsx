import { Link } from 'react-router-dom'
import { ArrowUpRight, Star } from 'lucide-react'
import type { Stock } from '../types/market'
import { useWatchlist } from '../hooks/watchlist'
export function StockTable({ stocks }: { stocks: Stock[] }) {
  const { ids, toggle, busy } = useWatchlist()
  return <div className="table-wrap"><table><thead><tr><th scope="col">Instrument</th><th scope="col">Exchange</th><th scope="col">Sector</th><th scope="col">Status</th><th scope="col">Watch</th><th scope="col"><span className="sr-only">Details</span></th></tr></thead><tbody>{stocks.map(s => <tr key={s.id}><td><Link className="instrument" to={`/stocks/${s.id}`}><span className="ticker-mark">{s.symbol.slice(0, 2)}</span><span><strong>{s.symbol}</strong><small>{s.companyName}</small></span></Link></td><td>{s.exchange}</td><td className="muted">{s.sector ?? '—'}</td><td><span className={`pill ${s.active ? 'positive' : 'muted'}`}>{s.active ? 'Active' : 'Inactive'}</span></td><td><button className={`icon-button ${ids.includes(s.id) ? 'starred' : ''}`} disabled={busy} aria-pressed={ids.includes(s.id)} aria-label={`${ids.includes(s.id) ? 'Remove' : 'Add'} ${s.symbol} ${ids.includes(s.id) ? 'from' : 'to'} watchlist`} onClick={() => toggle(s.id)}><Star size={18} fill={ids.includes(s.id) ? 'currentColor' : 'none'}/></button></td><td><Link className="icon-button" to={`/stocks/${s.id}`} aria-label={`Open ${s.symbol}`}><ArrowUpRight size={18}/></Link></td></tr>)}</tbody></table></div>
}
