import { useState } from 'react'
import { useIsMutating, useMutation, useQueryClient } from '@tanstack/react-query'
import { Database, RefreshCw } from 'lucide-react'
import { market } from '../api/market'
import { errorMessage } from '../api/client'
import type { Interval } from '../types/market'
import { dateRange } from '../utils/analytics'
import { istDate } from '../utils/format'
export function HistoryControls({ id, interval, active }: { id: number; interval: Interval; active: boolean }) {
  const client = useQueryClient()
  const writing = useIsMutating({ mutationKey: ['market-write'] }) > 0
  const today = istDate(new Date())
  const max = interval === 'ONE_DAY' ? 1827 : 30
  const [days, setDays] = useState(interval === 'ONE_DAY' ? 365 : 30)
  const [from, setFrom] = useState(() => istDate(new Date(Date.now() - (interval === 'ONE_DAY' ? 730 : 28) * 86_400_000)))
  const [to, setTo] = useState(today)
  const [validation, setValidation] = useState('')
  const [mode, setMode] = useState<'sync' | 'backfill'>('sync')
  const mutation = useMutation({ mutationKey: ['market-write'], mutationFn: (request: { mode: 'sync'; days: number } | { mode: 'backfill'; from: string; to: string }) => request.mode === 'sync' ? market.sync(id, interval, request.days) : market.backfill(id, interval, request.from, request.to),
    onSuccess: async () => { await client.invalidateQueries({ queryKey: ['analysis', id] }); await client.invalidateQueries({ queryKey: ['advanced', id] }); await client.invalidateQueries({ queryKey: ['market-freshness', id] }) } })
  return <div className="history-controls"><div className="segmented"><button type="button" disabled={mutation.isPending} className={mode === 'sync' ? 'selected' : ''} onClick={() => { setMode('sync'); setValidation(''); mutation.reset() }}>Incremental sync</button><button type="button" disabled={mutation.isPending} className={mode === 'backfill' ? 'selected' : ''} onClick={() => { setMode('backfill'); setValidation(''); mutation.reset() }}>Historical backfill</button></div>
    <p className="muted small">{mode === 'sync' ? 'Refresh from the latest stored candle. Lookback applies only when no history exists.' : 'Fetch an explicit range, including older history. Overlapping candles are upserted.'}</p>
    <form onSubmit={e => { e.preventDefault(); if (writing) return; setValidation(''); mutation.reset(); try {
      if (mode === 'sync') { if (!Number.isInteger(days) || days < 1 || days > max) throw new Error(`Lookback must be 1–${max} days.`); mutation.mutate({ mode, days }) }
      else { const range = dateRange(from, to); if (Date.parse(range.to) - Date.parse(range.from) > max * 86_400_000) throw new Error(`Maximum range is ${max} days.`); mutation.mutate({ mode, ...range }) }
    } catch (error) { setValidation(error instanceof Error ? error.message : 'Invalid range.') } }}>
      <div className="history-fields">{mode === 'sync' ? <label>Initial lookback (days)<input type="number" min={1} max={max} required value={days || ''} onChange={e => setDays(Number(e.target.value))}/></label> : <><label>From (IST)<input type="date" required max={today} value={from} onChange={e => setFrom(e.target.value)}/></label><label>To (IST, inclusive)<input type="date" required max={today} value={to} onChange={e => setTo(e.target.value)}/></label></>}
      <button type="submit" className="button primary" disabled={!active || writing}>{mutation.isPending ? <RefreshCw size={16} className="spin"/> : <Database size={16}/>} {mutation.isPending ? 'Working…' : mode === 'sync' ? 'Sync candles' : 'Fetch history'}</button></div>
    </form>
    {!active && <p className="muted small">Inactive instruments cannot be synchronized.</p>}
    {validation && <p className="negative small" role="alert">{validation}</p>}
    {mutation.isError && <p className="negative small" role="alert">{errorMessage(mutation.error)} Check that SmartAPI is enabled; do not blindly retry a timed-out write.</p>}
    {mutation.isSuccess && <p className="positive small" role="status">Fetched {mutation.data.candlesFetched} candles. Stored analysis refreshed; fetched count is not the number of new rows.</p>}
    <p className="muted small">Requires SmartAPI enabled in Spring Boot. Manual requests remain available; automatic history uses the separate background engine.</p>
  </div>
}
