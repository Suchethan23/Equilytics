import { useEffect, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { activeJob, engine } from '../api/engine'
import type { Interval, Stock } from '../types/market'
import { ErrorState } from './UI'
import { dateTime } from '../utils/format'

// Read-only coverage polling. Explicit POST only for missing history or a verified stale daily target.
export function AutomaticHistory({ stock, interval, empty }: { stock: Stock; interval: Interval; empty: boolean }) {
  const client = useQueryClient()
  const status = useQuery({ queryKey: ['engine-status'], queryFn: ({ signal }) => engine.status(signal), staleTime: 15_000 })
  const enabled = !!status.data?.enabled && status.data.exchanges.includes(stock.exchange) && stock.active && !!stock.symbolToken
  const coverageKey = ['market-freshness', stock.id, interval] as const
  const coverage = useQuery({ queryKey: coverageKey, queryFn: ({ signal }) => engine.freshness(stock.id, interval, signal), enabled, staleTime: 30_000, refetchInterval: 60_000 })
  const [jobId, setJobId] = useState<number | null>(null)
  const requested = useRef(new Set<string>())
  const refreshed = useRef<number | null>(null)
  const request = useMutation({ mutationFn: () => engine.ensure(stock.id, interval), onSuccess: result => { setJobId(result.job?.id ?? null); void client.invalidateQueries({ queryKey: coverageKey }) } })
  const { mutate } = request
  const job = useQuery({ queryKey: ['market-job', jobId], queryFn: ({ signal }) => engine.job(jobId!, signal), enabled: jobId !== null,
    refetchInterval: q => q.state.data && !activeJob(q.state.data.status) ? false : 3000, staleTime: 0 })
  const current = coverage.data
  const lastSeen = useRef<string | null | undefined>(undefined)
  useEffect(() => {
    if (!current) return
    if (lastSeen.current !== undefined && lastSeen.current !== current.latestStored) {
      void client.invalidateQueries({ queryKey: ['analysis', stock.id] })
      void client.invalidateQueries({ queryKey: ['advanced', stock.id] })
    }
    lastSeen.current = current.latestStored
  }, [current, client, stock.id])
  const target = current?.state === 'NO_DATA' ? `history:${current.targetSession ?? 'unknown'}` : `daily:${current?.targetSession}`
  const busy = request.isPending || (jobId !== null && (!job.data || activeJob(job.data.status)))
  useEffect(() => {
    if (enabled && current?.needsJob && !busy && !requested.current.has(target)) {
      requested.current.add(target); mutate()
    }
  }, [enabled, current?.needsJob, busy, target, mutate])
  const terminal = job.data?.status
  useEffect(() => {
    if (jobId !== null && terminal && !activeJob(terminal) && refreshed.current !== jobId) {
      refreshed.current = jobId
      // A concurrent HISTORY job may have won the active slot when a DAILY job was requested.
      // Once it is terminal, permit a single new DAILY request for that target.
      if (job.data?.kind === 'HISTORY' && current?.targetSession) requested.current.delete(`daily:${current.targetSession}`)
      void client.invalidateQueries({ queryKey: ['analysis', stock.id] })
      void client.invalidateQueries({ queryKey: ['advanced', stock.id] })
      void client.invalidateQueries({ queryKey: ['market-freshness', stock.id] })
    }
  }, [terminal, jobId, client, stock.id, job.data?.kind, current?.targetSession])
  if (status.isError || coverage.isError) return <p className="muted small">Automatic freshness status unavailable. Stored charts and manual controls remain available.</p>
  if (!enabled) return empty ? <p className="muted small">Automatic history is disabled or unavailable. Use manual history controls.</p> : null
  if (!current) return <p className="muted small">Checking stored data…</p>
  const descriptions = {
    SESSION_UNCONFIRMED: 'Session present; post-close refresh not yet recorded',
    NO_DATA: 'No stored candles', STALE: 'Verified session is missing', SESSION_PRESENT: 'Latest verified session is present; finality and completeness not certified',
    LIMITED_HISTORY: 'Latest verified session present; fewer than 100 stored bars. Use historical backfill if more history exists.',
    CALENDAR_UNKNOWN: 'No recent verified exchange session; freshness unknown', INTRADAY_UNVERIFIED: 'Intraday coverage not verified; use manual sync if needed',
  }
  return <div className="notice" role="status"><div><strong>{descriptions[current.state]}</strong><p className="small">Last stored: {dateTime(current.latestStored)} · Verified daily target: {current.targetSession ?? 'unknown'}.</p>
    {!current.eligible && <p className="small">Automatic requests blocked for this instrument. Check lifecycle review in Data management.</p>}
    {request.isError && <ErrorState error={request.error}/>}
    {job.isError && <ErrorState error={job.error} retry={() => void job.refetch()}/>}
    {request.isPending && <p className="small">Requesting background update…</p>}
    {job.data && <p className="small">Job #{job.data.id} · {job.data.kind} · <strong>{job.data.status}</strong> · attempt {job.data.attempts}/3. {activeJob(job.data.status) ? 'Cached data remains available.' : job.data.status === 'COMPLETED' ? `${job.data.candlesFetched ?? 0} candles fetched; refreshing chart.` : 'Review Data management before retrying.'}</p>}
  </div></div>
}
