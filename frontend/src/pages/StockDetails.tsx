import { useState } from 'react'
import { useParams, Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, RefreshCw, Star } from 'lucide-react'
import { market } from '../api/market'
import { research } from '../api/research'
import { isNotFound } from '../api/client'
import { defaults, intervals } from '../types/market'
import type { Interval, Settings, Stock } from '../types/market'
import { Empty, ErrorState, Loading, Metric, Panel } from '../components/UI'
import { FinancialChart, initialOverlays } from '../components/FinancialChart'
import type { Overlays } from '../components/FinancialChart'
import { IndicatorSettings } from '../components/IndicatorSettings'
import { HistoryControls } from '../components/HistoryControls'
import { AdvancedResearch } from '../components/AdvancedResearch'
import { LivePilotChart } from '../components/LivePilotChart'
import { AutomaticHistory } from '../components/AutomaticHistory'
import { useAuth, usePreferences } from '../hooks/auth'
import { useWatchlist } from '../hooks/watchlist'
import { performance, volumeStats, ordered } from '../utils/analytics'
import { dateTime, money, number, percent, tone } from '../utils/format'
export function StockDetails() {
  const { id: raw } = useParams(), id = Number(raw)
  if (!raw || !/^\d+$/.test(raw) || !Number.isSafeInteger(id) || id <= 0) return <Empty text="Invalid stock ID."/>
  return <Detail key={id} id={id}/>
}
function Detail({ id }: { id: number }) {
  const stock = useQuery({ queryKey: ['stock', id], queryFn: ({ signal }) => market.stock(id, signal) })
  if (stock.isPending) return <Loading text="Loading instrument…"/>
  if (stock.isError) return <ErrorState error={stock.error} retry={() => void stock.refetch()}/>
  return <Research stock={stock.data}/>
}
const overlayLabels: Record<keyof Overlays, string> = { sma: 'SMA', ema: 'EMA', supertrend: 'Supertrend', volume: 'Volume', rsi: 'RSI', macd: 'MACD', signals: 'Signals', bollinger: 'Bollinger Bands', vwap: 'Observed VWAP (intraday)' }
function Research({ stock }: { stock: Stock }) {
  const id = stock.id
  const { session } = useAuth(), prefs=usePreferences().data, admin=session.user?.role==='ADMIN'
  const { ids, toggle, busy } = useWatchlist()
  const [interval, setInterval] = useState<Interval>(prefs?.defaultInterval ?? 'ONE_DAY'), [limit, setLimit] = useState(250), [settings, setSettings] = useState<Settings>(prefs?.indicators ?? defaults), [overlays, setOverlays] = useState(initialOverlays)
  const analysis = useQuery({ queryKey: ['analysis', id, interval, limit, settings], queryFn: ({ signal }) => market.analysis(id, interval, limit, settings, signal) })
  const advanced = useQuery({ queryKey: ['advanced', id, interval, limit], queryFn: ({ signal }) => research.advanced(id, interval, limit, signal) })
  const daily = useQuery({ queryKey: ['analysis', id, 'ONE_DAY', 500, defaults], queryFn: ({ signal }) => market.analysis(id, 'ONE_DAY', 500, defaults, signal) })
  // Quote is intentionally manual: do not consume broker rate limits on navigation.
  const quote = useQuery({ queryKey: ['quote', id], queryFn: ({ signal }) => market.quote(id, signal), enabled: false, staleTime: 0 })
  const points = analysis.data?.points ?? [], last = ordered(points).at(-1), dailyPoints = daily.data?.points ?? [], lastDaily = ordered(dailyPoints).at(-1)
  const volume = volumeStats(dailyPoints)
  const returns = performance(dailyPoints)
  const starred = ids.includes(id)
  return <><Link className="back-link" to="/stocks"><ArrowLeft size={16}/> Stock explorer</Link><div className="page-heading stock-heading"><div><span className="eyebrow">{stock.exchange} / EQUITY · {stock.active ? 'ACTIVE' : 'INACTIVE'}</span><h1>{stock.symbol}</h1><p>{stock.companyName} {stock.sector ? `· ${stock.sector}` : ''}</p></div><button className={`button ${starred ? 'starred' : ''}`} disabled={busy} aria-pressed={starred} onClick={() => toggle(id)}><Star size={18} fill={starred ? 'currentColor' : 'none'}/>{starred ? 'Saved' : 'Watch stock'}</button></div>
    <div className="quote-strip"><div><span className="muted small">{quote.data?.ltp != null ? 'Latest requested quote' : 'Last stored daily close'}</span><div className="price">{money(quote.data?.ltp ?? lastDaily?.close)} {quote.data?.ltp != null && <span className={tone(quote.data.percentChange)}>{percent(quote.data.percentChange)}</span>}</div><small className="muted">{quote.data?.ltp != null ? `Provider feed time: ${quote.data.exchFeedTime ?? 'Not supplied'} (as returned)` : dateTime(lastDaily?.timestamp)}</small></div>{admin && <div className="quote-actions"><button className="button" disabled={quote.isFetching || !stock.active || !stock.symbolToken} onClick={() => void quote.refetch()}><RefreshCw size={16} className={quote.isFetching ? 'spin' : ''}/> {quote.isFetching ? 'Fetching…' : 'Get quote'}</button><small className="muted">Manual refresh · may be delayed</small></div>}</div>
    {quote.isError && <div className="notice" role="alert">{isNotFound(quote.error) ? 'Quote endpoint unavailable. Check ANGEL_ENABLED in the backend.' : <ErrorState error={quote.error}/>}</div>}
    {quote.data && <div className="metric-grid four compact"><Metric label="Quote open" value={money(quote.data.open)}/><Metric label="Quote high / low" value={`${number(quote.data.high)} / ${number(quote.data.low)}`}/><Metric label="Previous close" value={money(quote.data.close)}/><Metric label="Quote volume" value={number(quote.data.tradeVolume, 0)}/></div>}
    <Panel title="Price & technical analysis" subtitle="Completed candles from PostgreSQL · exchange time displayed in IST" action={<button className="button" disabled={analysis.isFetching} onClick={() => { void analysis.refetch(); void advanced.refetch() }}><RefreshCw size={16} className={analysis.isFetching ? 'spin' : ''}/> Refresh</button>}>
      <div className="chart-toolbar"><div className="segmented" aria-label="Candle interval">{intervals.map(([key, label]) => <button key={key} className={interval === key ? 'selected' : ''} aria-pressed={interval === key} onClick={() => setInterval(key)}>{label}</button>)}</div><label className="inline-label">Bars<select value={limit} onChange={e => setLimit(Number(e.target.value))}>{[50,100,250,500,1000].map(n => <option key={n}>{n}</option>)}</select></label></div>
      <div className="overlay-controls">{(Object.keys(overlayLabels) as (keyof Overlays)[]).map(key => <label key={key}><input type="checkbox" checked={overlays[key]} onChange={e => setOverlays(old => ({ ...old, [key]: e.target.checked }))}/>{overlayLabels[key]}</label>)}</div>
      {analysis.isPending ? <Loading text="Loading stored candles…"/> : analysis.isError ? <ErrorState error={analysis.error} retry={() => void analysis.refetch()}/> : points.length ? <><FinancialChart points={points} interval={interval} overlays={overlays} advanced={advanced.isError ? undefined : advanced.data?.points}/><p className="chart-note">{points.length} completed bars · {analysis.data?.unfinishedBarExcluded ? 'Newest unfinished bar excluded.' : 'No unfinished bar excluded.'} Drag to pan, scroll to zoom. Chart markers are strategy outputs, not trade instructions.</p></> : <Empty text="No stored candles for this interval. An administrator can synchronize history."/>}
      {admin && <AutomaticHistory key={`${id}-${interval}`} stock={stock} interval={interval} empty={analysis.isSuccess && points.length === 0}/>}
    </Panel>
    <AdvancedResearch id={id} interval={interval} limit={limit}/>
    {admin && <LivePilotChart id={id}/>}
    <div className="metric-grid four"><Metric label={`SMA (${settings.smaPeriod})`} value={number(last?.sma)}/><Metric label={`EMA (${settings.emaPeriod})`} value={number(last?.ema)}/><Metric label={`RSI (${settings.rsiPeriod})`} value={number(last?.rsi)}/><Metric label="MACD / signal" value={`${number(last?.macd)} / ${number(last?.macdSignal)}`}/><Metric label="MACD histogram" value={number(last?.macdHistogram)}/><Metric label="Supertrend" value={number(last?.supertrend)}/><Metric label="Trend direction" value={last?.supertrendDirection === 1 ? 'Bullish' : last?.supertrendDirection === -1 ? 'Bearish' : '—'} color={last?.supertrendDirection === 1 ? 'positive' : last?.supertrendDirection === -1 ? 'negative' : 'muted'}/><Metric label="Last bar signal" value={last?.supertrendSignal ?? '—'} note={last ? dateTime(last.timestamp) : 'No data'}/></div>
    <div className="two-grid"><Panel title="Historical performance" subtitle="Trailing price returns from the latest completed daily close, not total returns.">{daily.isPending ? <Loading/> : daily.isError ? <ErrorState error={daily.error} retry={() => void daily.refetch()}/> : <><div className="comparison-list">{returns.map(r => <div key={r.label}><span>{r.label}<small>{r.baseline ? `Baseline ${r.baseline}` : 'Insufficient history'}</small></span><strong className={tone(r.value)}>{percent(r.value)}</strong></div>)}</div><p className="chart-note">As of {dateTime(lastDaily?.timestamp)}. Prior trading close at or before each calendar anchor (within 7 days); daily return uses previous stored bar. No corporate-action adjustment assumed.</p></>}</Panel><Panel title="Daily volume" subtitle="Latest completed session versus prior stored sessions.">{daily.isPending ? <Loading/> : daily.isError ? <ErrorState error={daily.error}/> : <div className="comparison-list"><div><span>Latest volume</span><strong>{number(volume.latest, 0)}</strong></div><div><span>Prior 20-bar average</span><strong>{number(volume.average, 0)}</strong></div><div><span>Relative volume</span><strong>{volume.relative == null ? '—' : `${number(volume.relative)}×`}</strong></div><div><span>Previous bar change</span><strong className={tone(volume.change)}>{percent(volume.change)}</strong></div></div>}</Panel></div>
    <div className="two-grid">{admin && <Panel title="Market data management" subtitle={`Selected interval: ${interval}`}><HistoryControls key={interval} id={id} interval={interval} active={stock.active}/></Panel>}<Panel title="Indicator settings" subtitle="Applied to the current stock chart, not persisted."><IndicatorSettings value={settings} onApply={setSettings}/></Panel></div>
    <Panel title="Company news & sentiment" subtitle="Not connected yet"><p className="muted">News ingestion, corporate announcements and sentiment scoring require a backend provider. No fabricated headlines or scores are shown.</p><Link className="text-link" to="/news">View planned capabilities</Link></Panel>
  </>
}
