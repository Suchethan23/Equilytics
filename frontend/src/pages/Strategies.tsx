import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { strategies } from '../api/strategies'
import type { Rule, Saved, Evaluation, Backtest } from '../api/strategies'
import { market } from '../api/market'
import { useAuth } from '../hooks/auth'
import { intervals } from '../types/market'
import type { Interval } from '../types/market'
import { Empty, ErrorState, Loading, Metric, Panel } from '../components/UI'
import { dateTime, number, percent } from '../utils/format'

const rules: Record<Rule,string> = {
  SUPERTREND:'Supertrend (10, 3)',
  EMA_RSI:'Close above EMA + RSI threshold',
  MACD_ADX:'Positive MACD histogram + ADX ≥ 25',
  BOLLINGER_VOLUME:'Prior 20-bar upper band breakout + volume ≥ 1.5×',
}
export function StrategiesPage(){
  const {session}=useAuth(), user=session.user?.id, qc=useQueryClient()
  const list=useQuery({queryKey:['strategies',user],queryFn:({signal})=>strategies.list(signal)})
  const events=useQuery({queryKey:['strategy-events',user],queryFn:({signal})=>strategies.events(signal),refetchInterval:30000})
  const stocks=useQuery({queryKey:['stocks'],queryFn:({signal})=>market.stocks(signal)})
  const [name,setName]=useState(''),[stock,setStock]=useState(''),[interval,setInterval]=useState<Interval>('ONE_DAY')
  const [rule,setRule]=useState<Rule>('SUPERTREND'),[ema,setEma]=useState(20),[rsi,setRsi]=useState(50),[gate,setGate]=useState(false),[cost,setCost]=useState(10)
  const [selected,setSelected]=useState<number|null>(null),[limit,setLimit]=useState(250)
  const [evaluation,setEvaluation]=useState<{id:number;value:Evaluation}|null>(null)
  const refresh=()=>{void qc.invalidateQueries({queryKey:['strategies',user]});void qc.invalidateQueries({queryKey:['strategy-events',user]})}
  const create=useMutation({mutationFn:()=>strategies.create({name,stockId:Number(stock),interval,config:{rule,emaPeriod:ema,rsiFloor:rsi,dailyGate:interval!=='ONE_DAY'&&gate,costBps:cost}}),
    onSuccess:s=>{setName('');setSelected(s.id);refresh()}})
  const action=useMutation({mutationFn:async ({s,kind}:{s:Saved;kind:'toggle'|'evaluate'|'delete'})=>{
    if(kind==='toggle')await strategies.monitor(s.id,!s.monitorEnabled)
    if(kind==='evaluate')setEvaluation({id:s.id,value:await strategies.evaluate(s.id)})
    if(kind==='delete'){await strategies.remove(s.id);if(selected===s.id)setSelected(null)}
  },onSuccess:refresh})
  const backtest=useQuery({queryKey:['strategy-backtest',user,selected,limit],queryFn:({signal})=>strategies.backtest(selected!,limit,signal),enabled:selected!==null})
  const label=(id:number)=>stocks.data?.find(s=>s.id===id)?.symbol??String(id)
  return <><div className="page-heading"><div><span className="eyebrow">STRATEGY LAB</span><h1>Strategies & alerts</h1><p>Private research rules, historical simulations and confirmed daily signal transitions. No trade execution.</p></div></div>
  <Panel title="Create strategy" subtitle="Choose a rule and instrument. Settings are immutable after saving; create a new strategy to change them.">
    {stocks.isPending?<Loading/>:stocks.isError?<ErrorState error={stocks.error}/>:<form onSubmit={e=>{e.preventDefault();create.mutate()}}>
      <div className="chart-toolbar">
        <label className="inline-label">Name<input required maxLength={80} value={name} onChange={e=>setName(e.target.value)}/></label>
        <label className="inline-label">Instrument<select required value={stock} onChange={e=>setStock(e.target.value)}><option value="">Choose…</option>{stocks.data.map(s=><option key={s.id} value={s.id}>{s.symbol} · {s.exchange}</option>)}</select></label>
        <label className="inline-label">Timeframe<select value={interval} onChange={e=>{setInterval(e.target.value as Interval);setGate(false)}}>{intervals.map(([v,l])=><option key={v} value={v}>{l}</option>)}</select></label>
        <label className="inline-label">Rule<select value={rule} onChange={e=>setRule(e.target.value as Rule)}>{Object.entries(rules).map(([v,l])=><option key={v} value={v}>{l}</option>)}</select></label>
      </div>
      <div className="chart-toolbar">
        {rule==='EMA_RSI'&&<><label className="inline-label">EMA period<input type="number" min={2} max={50} required value={ema} onChange={e=>setEma(Number(e.target.value))}/></label><label className="inline-label">RSI floor<input type="number" min={0} max={100} required value={rsi} onChange={e=>setRsi(Number(e.target.value))}/></label></>}
        <label className="inline-label">Cost per side (bps)<input type="number" min={0} max={100} required value={cost} onChange={e=>setCost(Number(e.target.value))}/></label>
        {interval!=='ONE_DAY'&&<label><input type="checkbox" checked={gate} onChange={e=>setGate(e.target.checked)}/> Prior completed daily close above EMA20</label>}
        <button className="button primary" disabled={create.isPending||!stock||!name.trim()}>Save strategy</button>
      </div>
    </form>}
    {create.isError&&<ErrorState error={create.error}/>}
  </Panel>
  <Panel title="My strategies" subtitle="Monitoring is daily only and requires 120 consecutive confirmed sessions plus verified calendar and identity evidence. First evaluation establishes a baseline. Background evaluation requires explicit backend startup; Evaluate runs manually.">
    {list.isPending?<Loading/>:list.isError?<ErrorState error={list.error}/>:!list.data.length?<Empty text="No saved strategies yet."/>:<div className="table-wrap"><table><thead><tr><th>Name</th><th>Instrument</th><th>Rule</th><th>Monitor</th><th>Last evaluation</th><th>Actions</th></tr></thead><tbody>{list.data.map(s=><tr key={s.id}><td>{s.name}</td><td>{label(s.stockId)} · {s.interval}</td><td>{rules[s.config.rule]}</td><td>{s.monitorEnabled?'Armed':'Off'}</td><td>{s.lastSession??'—'} {s.lastState??''}{evaluation?.id===s.id&&<div>{evaluation.value.status}</div>}</td><td><div className="overlay-controls">
      <button className="button" onClick={()=>setSelected(s.id)}>Backtest</button>
      <button className="button" disabled={action.isPending||s.interval!=='ONE_DAY'} onClick={()=>action.mutate({s,kind:'toggle'})}>{s.monitorEnabled?'Disable':'Enable'}</button>
      <button className="button" disabled={action.isPending||!s.monitorEnabled} onClick={()=>action.mutate({s,kind:'evaluate'})}>Evaluate</button>
      <button className="button" disabled={action.isPending} onClick={()=>{if(window.confirm('Delete this strategy and its signal history?'))action.mutate({s,kind:'delete'})}}>Delete</button>
    </div></td></tr>)}</tbody></table></div>}
    {action.isError&&<ErrorState error={action.error}/>}
  </Panel>
  <Panel title="Historical simulation" subtitle="Long/flat, fractional position, next observed bar open, per-side costs. No shorting, dividends, corporate-action adjustments or guaranteed fills." action={<label className="inline-label">Bars<select value={limit} onChange={e=>setLimit(Number(e.target.value))}>{[50,100,250,500,1000].map(n=><option key={n}>{n}</option>)}</select></label>}>
    {selected===null?<Empty text="Select Backtest on a saved strategy."/>:backtest.isPending?<Loading/>:backtest.isError?<ErrorState error={backtest.error} retry={()=>void backtest.refetch()}/>:backtest.data?<Results data={backtest.data}/>:null}
  </Panel>
  <Panel title="Signal history" subtitle="Local receipts for confirmed transitions. Telegram is an optional operator-bound private-chat pilot; SENT means HTTP accepted, not read.">
    {events.isPending?<Loading/>:events.isError?<ErrorState error={events.error}/>:!events.data.length?<Empty text="No confirmed transitions yet."/>:<div className="table-wrap"><table><thead><tr><th>Strategy</th><th>Session</th><th>Previous</th><th>State</th><th>Delivery</th></tr></thead><tbody>{events.data.map(e=><tr key={e.id}><td>{e.name}</td><td>{e.sessionDate}</td><td>{e.previousState}</td><td>{e.state}</td><td>{e.deliveryStatus}</td></tr>)}</tbody></table></div>}
  </Panel></>
}
function Results({data}:{data:Backtest}){
  const r=data.result,values=r.equity.map(e=>e.value),lo=Math.min(100,...values),hi=Math.max(100,...values),span=Math.max(1,hi-lo)
  if(r.observations<2||!r.knownSignals)return <Empty text={`Insufficient stored observations or indicator warm-up (${r.observations} bars).`}/>
  return <>
    <p className="chart-note">{r.observations} simulated observations · {r.knownSignals} with known state · {data.confirmedObservations} confirmed observations in loaded window including warm-up. Stored data may contain gaps or unconfirmed prices.</p>
    <div className="metrics-grid"><Metric label="Simulated return" value={percent(r.returnPct)}/><Metric label="Close-marked max drawdown" value={`${number(r.maxDrawdownPct)}%`}/><Metric label="Closed trades" value={r.closedTrades}/><Metric label="Win rate" value={r.winRatePct==null?'—':`${number(r.winRatePct)}%`}/><Metric label="Profit factor" value={number(r.profitFactor)}/><Metric label="End position" value={r.openPosition?'Open · marked to close':'Flat'}/></div>
    <svg viewBox="0 0 700 230" role="img" aria-label="Simulated equity, starting at 100" style={{width:'100%',maxHeight:300}}>
      {[0,1,2,3,4].map(i=><g key={i}><line x1="60" x2="680" y1={15+i*48} y2={15+i*48} stroke="#334155"/><text x="5" y={19+i*48} fill="currentColor" fontSize="11">{number(hi-i*span/4)}</text></g>)}
      <polyline fill="none" stroke="#62b8ff" strokeWidth="2" points={values.map((v,i)=>`${60+i*620/Math.max(1,values.length-1)},${15+(hi-v)*192/span}`).join(' ')}/>
    </svg>
    <div className="table-wrap"><table><thead><tr><th>Entry (IST)</th><th>Exit (IST)</th><th>Entry open</th><th>Exit open</th><th>Net return</th></tr></thead><tbody>{r.trades.map((t,i)=><tr key={i}><td>{dateTime(t.entry)}</td><td>{dateTime(t.exit)}</td><td>{number(t.entryPrice)}</td><td>{number(t.exitPrice)}</td><td>{percent(t.returnPct)}</td></tr>)}</tbody></table></div>
    {!r.trades.length&&<p className="chart-note">No closed trades in this window.</p>}
  </>
}
