import { useState } from 'react'
import { useQueries, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { market } from '../api/market'
import { defaults, intervals } from '../types/market'
import type { Interval } from '../types/market'
import { usePreferences } from '../hooks/auth'
import { useWatchlist } from '../hooks/watchlist'
import { Empty, ErrorState, Loading, Panel } from '../components/UI'
import { dateTime, number } from '../utils/format'
import { ordered } from '../utils/analytics'
export function Signals() {
  const prefs=usePreferences().data
  const { ids } = useWatchlist(), [interval, setInterval] = useState<Interval>(prefs?.defaultInterval ?? 'ONE_DAY'), [enabled, setEnabled] = useState(false)
  const stocks = useQuery({ queryKey: ['stocks'], queryFn: ({ signal }) => market.stocks(signal) })
  const saved = (stocks.data ?? []).filter(s => ids.includes(s.id)).slice(0, 20)
  const results = useQueries({ queries: saved.map(s => ({ queryKey: ['analysis', s.id, interval, 1, defaults], queryFn: ({ signal }: { signal: AbortSignal }) => market.analysis(s.id, interval, 1, defaults, signal), enabled })) })
  return <><div className="page-heading"><div><span className="eyebrow">STRATEGY WORKSPACE</span><h1>Signal monitor</h1><p>On-demand Supertrend snapshots for up to 20 saved instruments using stored candles.</p></div></div><Panel title="Watchlist signals" subtitle="Default Supertrend (10, 3) · completed candles only · no scheduled monitoring or alerts"><div className="filters"><label>Timeframe<select value={interval} onChange={e => { setEnabled(false); setInterval(e.target.value as Interval) }}>{intervals.map(([key,label]) => <option key={key} value={key}>{label}</option>)}</select></label><button className="button primary" disabled={!saved.length || results.some(r => r.isFetching)} onClick={() => { if (enabled) results.forEach(r => void r.refetch()); else setEnabled(true) }}>Evaluate stored signals</button></div>{stocks.isPending ? <Loading/> : stocks.isError ? <ErrorState error={stocks.error}/> : !saved.length ? <Empty text="Star instruments in the stock explorer first."/> : <div className="table-wrap"><table><thead><tr><th>Stock</th><th>Trend</th><th>Last bar signal</th><th>RSI</th><th>Candle time</th></tr></thead><tbody>{saved.map((s,i) => { const result = results[i], p = enabled ? ordered(result.data?.points ?? []).at(-1) : undefined; return <tr key={s.id}><td><Link className="text-link" to={`/stocks/${s.id}`}>{s.symbol}</Link></td><td className={p?.supertrendDirection === 1 ? 'positive' : p?.supertrendDirection === -1 ? 'negative' : 'muted'}>{!enabled ? 'Not evaluated' : result.isFetching ? 'Loading…' : result.isError ? 'Error' : p?.supertrendDirection === 1 ? 'Bullish' : p?.supertrendDirection === -1 ? 'Bearish' : '—'}</td><td>{p?.supertrendSignal ?? '—'}</td><td>{number(p?.rsi)}</td><td>{dateTime(p?.timestamp)}</td></tr> })}</tbody></table></div>}<p className="chart-note">A last-bar signal of NONE is not the same as a neutral trend. This view does not detect new events or send notifications. Data may be stale until synchronized.</p><Link className="text-link" to="/alerts">Telegram alert roadmap</Link></Panel></>
}
