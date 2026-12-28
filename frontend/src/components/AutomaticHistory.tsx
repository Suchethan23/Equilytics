import { useEffect, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { activeJob, engine } from '../api/engine'
import type { Interval, Stock } from '../types/market'
import { ErrorState } from './UI'

// A single bounded POST per mounted stock/interval. The database is the deduplication authority.
export function AutomaticHistory({ stock, interval, empty }: { stock: Stock; interval: Interval; empty: boolean }) {
  const client = useQueryClient()
  const status = useQuery({ queryKey: ['engine-status'], queryFn: ({ signal }) => engine.status(signal), staleTime: 15_000 })
  const [jobId, setJobId] = useState<number | null>(null)
  const requested = useRef(false)
  const refreshed = useRef(false)
  const request = useMutation({ mutationFn: () => engine.history(stock.id, interval), onSuccess: job => setJobId(job.id) })
  const { mutate } = request
  const eligible = !!status.data?.enabled && status.data.exchanges.includes(stock.exchange) && stock.active && !!stock.symbolToken
  useEffect(() => {
    if (eligible && empty && !requested.current) { requested.current = true; mutate() }
  }, [eligible, empty, mutate])
  const job = useQuery({ queryKey: ['market-job', jobId], queryFn: ({ signal }) => engine.job(jobId!, signal), enabled: jobId !== null,
    refetchInterval: q => q.state.data && !activeJob(q.state.data.status) ? false : 3000, staleTime: 0 })
  const terminal = job.data?.status
  useEffect(() => {
    if (terminal && !activeJob(terminal) && !refreshed.current) {
      refreshed.current = true
      void client.invalidateQueries({ queryKey: ['analysis', stock.id] })
    }
  }, [terminal, client, stock.id])
  if (!empty && jobId === null) return null
  if (status.isError) return <p className="muted small">Automatic history status unavailable. Manual controls remain available.</p>
  if (!eligible) return <p className="muted small">Automatic history is disabled or unavailable for this instrument. Use manual history controls.</p>
  if (request.isError) return <ErrorState error={request.error}/>
  if (job.isError) return <ErrorState error={job.error} retry={() => void job.refetch()}/>
  if (!job.data) return <p className="muted small" role="status">Requesting background history…</p>
  return <div className="notice" role="status"><span>History job #{job.data.id}: <strong>{job.data.status}</strong> · attempt {job.data.attempts}/3. {activeJob(job.data.status) ? 'You can leave this page; the server continues the job.' : job.data.status === 'COMPLETED' ? `${job.data.candlesFetched ?? 0} candles fetched; chart refreshed.` : 'No complete result. Check Data management or use manual controls after reviewing the cause.'}</span></div>
}
