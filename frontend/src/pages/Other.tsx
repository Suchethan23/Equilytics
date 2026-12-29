import { useState } from 'react'
import { useIsMutating, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Bell, Database, LockKeyhole, Newspaper } from 'lucide-react'
import { market } from '../api/market'
import { engine } from '../api/engine'
import { dateTime } from '../utils/format'
import { ErrorState, Metric, Panel } from '../components/UI'
export function DataManagement() {
  const client = useQueryClient(), [confirmed, setConfirmed] = useState(false)
  const writing = useIsMutating({ mutationKey: ['market-write'] }) > 0
  const mutation = useMutation({ mutationKey: ['market-write'], mutationFn: market.importStocks, onSuccess: async () => { await client.invalidateQueries({ queryKey: ['stocks'] }); setConfirmed(false) } })
  return <><div className="page-heading"><div><span className="eyebrow">OPERATIONS</span><h1>Data management</h1><p>Maintain the local instrument master. Historical operations are on stock detail pages.</p></div></div><Panel title="Import NSE equities" subtitle="Read the configured local Angel One Scrip Master file."><div className="notice"><Database size={20}/><span>Bootstrap only: creates instruments when the NSE master is empty. Existing matching identities are skipped; other entries are reported as failed, never remapped. Use the audited remote refresh for new listings. No historical candles are fetched.</span></div><label className="check-line"><input type="checkbox" checked={confirmed} disabled={mutation.isPending} onChange={e => setConfirmed(e.target.checked)}/> I want to import instruments into the local database.</label><button className="button primary" disabled={!confirmed || writing} onClick={() => mutation.mutate()}>{mutation.isPending ? 'Importing…' : 'Import instruments'}</button>{mutation.isError && <ErrorState error={mutation.error}/>}</Panel>{mutation.data && <div className="metric-grid five">{Object.entries(mutation.data).map(([label, value]) => <Metric key={label} label={label} value={value}/>)}</div>}<EngineOperations/><DailyCoverage/><DailyFinality/><OperationalControls/><InstrumentLifecycle/><Panel title="Historical candles" subtitle="Sync and backfill by instrument and interval."><Link className="button" to="/stocks">Select an instrument</Link></Panel></>
}
function EngineOperations() {
  const status = useQuery({ queryKey: ['engine-status'], queryFn: ({ signal }) => engine.status(signal), refetchInterval: 10000 })
  if (status.isError) return <Panel title="Market data engine"><ErrorState error={status.error}/></Panel>
  if (!status.data) return <Panel title="Market data engine"><p className="muted">Loading status…</p></Panel>
  const data = status.data
  return <Panel title="Market data engine" subtitle="Durable history and daily jobs · local deployment only" action={<button className="button" onClick={() => void status.refetch()}>Refresh</button>}>
    <p className="muted">{data.enabled ? `Enabled for ${data.exchanges.join(', ')}. Daily scheduling ${data.dailyEnabled ? 'enabled (requires verified calendar)' : 'disabled'}.` : 'Disabled. Enable the engine in the backend when ready.'}</p>
    <div className="metric-grid four">{(['PENDING','RUNNING','RETRY','COMPLETED','FAILED','NO_DATA','SUPERSEDED'] as const).map(s => <Metric key={s} label={s} value={data.counts[s] ?? 0}/>)}</div>
    {data.enabled && <p className="muted small">Historical request budget today: {data.historicalRequestsUsed} / {data.historicalRequestLimit} (local safety cap, resets at midnight IST).</p>}
    {data.coverage.map(c => <p key={c.exchange} className="muted small">{c.exchange}: {c.targetSession ? `${c.completed} / ${c.eligible} daily jobs completed for ${c.targetSession}` : `${c.eligible} eligible instruments · no recent verified session in calendar`}{!c.budgetSufficientForMinimum && data.dailyEnabled ? " · Daily scheduling blocked: local request cap below eligible instrument count." : ""}</p>)}
    {data.recent.length > 0 && <div className="table-scroll"><table><thead><tr><th>Job</th><th>Stock</th><th>Interval</th><th>Status</th><th>Attempts</th><th>Updated</th></tr></thead><tbody>{data.recent.map(j => <tr key={j.id}><td>#{j.id} · {j.kind}</td><td><Link className="text-link" to={`/stocks/${j.stockId}`}>{j.stockId}</Link></td><td>{j.interval}</td><td>{j.status}{j.errorCode ? ` · ${j.errorCode}` : ''}</td><td>{j.attempts}</td><td>{dateTime(j.updatedAt)}</td></tr>)}</tbody></table></div>}
  </Panel>
}
function DailyCoverage() {
  const status = useQuery({ queryKey: ['engine-status'], queryFn: ({ signal }) => engine.status(signal) })
  const coverage = useQuery({ queryKey: ['daily-coverage'], queryFn: ({ signal }) => engine.dailyCoverage(signal), enabled: !!status.data?.enabled, refetchInterval: 30_000 })
  if (!status.data?.enabled) return null
  return <Panel title="Stored daily candle coverage" subtitle="Actual candle presence, not job counts or proof of finality" action={<button className="button" onClick={() => void coverage.refetch()}>Refresh</button>}>
    {coverage.isError ? <ErrorState error={coverage.error}/> : !coverage.data ? <p className="muted">Loading coverage…</p> : <>
      {coverage.data.exchanges.map(c => <div key={c.exchange}><p><strong>{c.exchange}</strong> · {c.targetSession ? `Latest known eligible session: ${c.targetSession}` : 'No recent verified session'}</p><div className="metric-grid four"><Metric label="Eligible" value={c.eligible}/><Metric label="Any daily history" value={c.withAnyDailyHistory}/><Metric label="Target candle present" value={c.withTargetCandle ?? 'Unknown'}/><Metric label="Target candle missing" value={c.missingTargetCandle ?? 'Unknown'}/></div></div>)}
      <p className="muted small">Calendar completeness and provider finality are separate checks. A present candle can be provisional.</p>
      <h3>Bulk daily staging history</h3><p className="muted small">Staged rows remain quarantined until an operator-approved promotion. Candidate matches are not verified mappings. See confirmation receipts below.</p>
      {coverage.data.stagedBatches.length === 0 ? <p className="muted">No staged batches.</p> : <div className="table-scroll"><table><thead><tr><th>Batch</th><th>Exchange</th><th>Session</th><th>Rows</th><th>Candidate matches</th></tr></thead><tbody>{coverage.data.stagedBatches.map(b => <tr key={b.id}><td>#{b.id}</td><td>{b.exchange}</td><td>{b.sessionDate}</td><td>{b.rowCount}</td><td>{b.candidateMatches}</td></tr>)}</tbody></table></div>}
    </>}
  </Panel>
}
function DailyFinality() {
  const status = useQuery({ queryKey: ['engine-status'], queryFn: ({ signal }) => engine.status(signal) })
  const finality = useQuery({ queryKey: ['daily-finality'], queryFn: ({ signal }) => engine.dailyFinality(signal), enabled: !!status.data?.enabled, refetchInterval: 30_000 })
  if (!status.data?.enabled) return null
  return <Panel title="Confirmed daily candle evidence" subtitle="Operator-reviewed bulk data · existing history is not automatically confirmed" action={<button className="button" onClick={() => void finality.refetch()}>Refresh</button>}>
    {finality.isError ? <ErrorState error={finality.error}/> : !finality.data ? <p className="muted">Loading confirmation evidence…</p> : <>
      {finality.data.exchanges.map(c => <div key={c.exchange}><p>{c.exchange} · {c.targetSession ?? 'No recent known session'}</p><Metric label="Confirmed target candles (eligible identities)" value={c.confirmedTargetCandles ?? 'Unknown'}/></div>)}
      <p className="muted small">Confirmation is recorded operator evidence, not independent certification of provider rights or finality. Unconfirmed candles remain available to existing analytics.</p>
      <h3>Recent promotion receipts</h3>
      {finality.data.promotions.length === 0 ? <p className="muted">No approved promotions.</p> : <div className="table-scroll"><table><thead><tr><th>Batch</th><th>Exchange</th><th>Session</th><th>Inserted</th><th>Matched</th><th>Promoted</th></tr></thead><tbody>{finality.data.promotions.map(p => <tr key={p.batchId}><td>#{p.batchId}</td><td>{p.exchange}</td><td>{p.sessionDate}</td><td>{p.insertedCount}</td><td>{p.matchedCount}</td><td>{dateTime(p.promotedAt)}</td></tr>)}</tbody></table></div>}
    </>}
  </Panel>
}
function OperationalControls() {
  const status = useQuery({ queryKey: ['engine-status'], queryFn: ({ signal }) => engine.status(signal) })
  const operations = useQuery({ queryKey: ['engine-operations'], queryFn: ({ signal }) => engine.operations(signal), enabled: !!status.data?.enabled, refetchInterval: 30_000 })
  if (!status.data?.enabled) return null
  return <Panel title="Operational safeguards" subtitle="Verified calendar coverage and durable snapshot attempts" action={<button className="button" onClick={() => void operations.refetch()}>Refresh</button>}>
    {operations.isError ? <ErrorState error={operations.error}/> : !operations.data ? <p className="muted">Loading operational status…</p> : <>
      {operations.data.calendars.map(c => <div key={c.exchange} className="notice"><div><strong>{c.exchange}: {c.complete ? 'Calendar window verified' : 'Calendar coverage incomplete'}</strong><p className="small">{c.verifiedDays} / {c.expectedDays} dates verified ({c.fromDate} to {c.throughDate}). {c.complete ? 'Other scheduling gates still apply.' : 'New market-wide daily scheduling blocked.'}</p></div></div>)}
      <p className="muted small">Explicit open and closed days required; verification expires after 30 days. This is not proof of provider finality.</p>
      {operations.data.refreshAttempts.length === 0 ? <p className="muted">No refresh attempts recorded since V6.</p> : <div className="table-scroll"><table><thead><tr><th>Attempt</th><th>Source</th><th>Started</th><th>Status</th><th>Accepted run</th></tr></thead><tbody>{operations.data.refreshAttempts.map(a => <tr key={a.id}><td>#{a.id}</td><td>{a.source}</td><td>{dateTime(a.startedAt)}</td><td>{a.status}{a.errorCode ? ` · ${a.errorCode}` : ''}</td><td>{a.runId ?? '—'}</td></tr>)}</tbody></table></div>}
    </>}
  </Panel>
}
function InstrumentLifecycle() {
  const status = useQuery({ queryKey: ['engine-status'], queryFn: ({ signal }) => engine.status(signal) })
  const master = useQuery({ queryKey: ['instrument-status'], queryFn: ({ signal }) => engine.instrumentStatus(signal), enabled: !!status.data?.enabled, refetchInterval: 60_000 })
  if (!status.data?.enabled) return null
  return <Panel title="Instrument lifecycle" subtitle="Latest accepted NSE snapshot · ambiguous identities require review" action={<button className="button" onClick={() => void master.refetch()}>Refresh</button>}>
    {master.isError ? <ErrorState error={master.error}/> : !master.data ? <p className="muted">Loading snapshot status…</p> : !master.data.latest ? <p className="muted">No accepted snapshot yet.</p> : <>
      <p className="muted">{master.data.latest.source} · {dateTime(master.data.latest.importedAt)} · {master.data.latest.created} newly discovered instruments · {master.data.reviewCount} review items (first 100 shown).</p>
      {master.data.reviews.length > 0 && <div className="table-scroll"><table><thead><tr><th>Stock ID</th><th>Observed symbol</th><th>Observed token</th><th>Reason</th></tr></thead><tbody>{master.data.reviews.map(r => <tr key={r.id}><td>{r.stockId ?? '—'}</td><td>{r.symbol}</td><td>{r.observedToken ?? '—'}</td><td>{r.reason}</td></tr>)}</tbody></table></div>}
      <p className="muted small">No automatic remapping or deletion. Review flagged instruments before requesting manual market data.</p>
    </>}
  </Panel>
}
const planned = {
  alerts: { title: 'Telegram alerts', Icon: Bell, text: 'Create user-specific rules for stock, timeframe and strategy changes.', tasks: ['Secure Telegram account linking', 'Persist alert rules and signal events', 'Evaluate completed candles on a schedule', 'Deduplicate and retry notification deliveries'] },
  news: { title: 'News & sentiment', Icon: Newspaper, text: 'Source-backed company news, exchange disclosures and market sentiment.', tasks: ['Licensed news and exchange data sources', 'Company and sector matching', 'Source links and publication times', 'Sentiment classification and corporate actions'] },
  login: { title: 'User accounts', Icon: LockKeyhole, text: 'Authentication is not implemented in the current Spring Boot backend.', tasks: ['Spring Security authentication', 'Secure password storage and session management', 'User-owned watchlists and alerts', 'Authorization for data-management operations'] },
}
export function Planned({ kind }: { kind: keyof typeof planned }) {
  const { title, Icon, text, tasks } = planned[kind]
  return <><div className="page-heading"><div><span className="eyebrow">PRODUCT ROADMAP</span><h1>{title}</h1><p>{text}</p></div><span className="pill">Planned</span></div><Panel title="Backend integration required"><div className="planned-hero"><Icon size={38}/><h3>Not available yet</h3><p>This screen reserves a place in the application. It does not create accounts, collect passwords, send messages or simulate market intelligence.</p></div><div className="steps">{tasks.map((task,i) => <p key={task}><b>{String(i+1).padStart(2,'0')}</b>{task}</p>)}</div><Link className="button" to="/stocks">Return to research</Link></Panel></>
}
export function SettingsPage() { return <><div className="page-heading"><div><span className="eyebrow">WORKSPACE</span><h1>Settings</h1><p>Local configuration and integration status.</p></div></div><Panel title="Application configuration"><div className="comparison-list"><div><span>Frontend</span><strong>React + TypeScript</strong></div><div><span>API path</span><strong>/api → localhost:8080</strong></div><div><span>Exchange display timezone</span><strong>Asia/Kolkata</strong></div><div><span>Watchlist storage</span><strong>Local browser</strong></div><div><span>User authentication</span><strong>Not implemented</strong></div><div><span>Telegram / news</span><strong>Not connected</strong></div></div></Panel><Panel title="Security"><p className="muted">Keep this workspace local until Spring Security and authorization are implemented. Configure database and broker credentials only in the backend environment. Never add secrets to frontend variables or source files.</p></Panel></> }
