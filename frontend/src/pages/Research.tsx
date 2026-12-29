import { useState } from 'react'
import { useQuery, useQueries } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { market } from '../api/market'
import { defaults } from '../types/market'
import { compareStored } from '../utils/comparison'
import { number, percent, tone } from '../utils/format'
import { Empty, ErrorState, Loading, Panel } from '../components/UI'
const colors=['#62b8ff','#e8b65b','#2bc99b','#f06b78','#a78bfa','#f1f5f9','#f97316','#94a3b8']
export function ResearchPage(){
  const stocks=useQuery({queryKey:['stocks'],queryFn:({signal})=>market.stocks(signal)})
  const [selected,setSelected]=useState<number[]>([]),[draft,setDraft]=useState(''),[limit,setLimit]=useState(100),[filter,setFilter]=useState('all'),[from,setFrom]=useState(''),[through,setThrough]=useState('')
  const queries=useQueries({queries:selected.map(id=>({queryKey:['analysis',id,'ONE_DAY',limit,defaults],queryFn:({signal}:{signal:AbortSignal})=>market.analysis(id,'ONE_DAY',limit,defaults,signal)}))})
  const ready=queries.length>0&&queries.every(q=>q.isSuccess&&!q.isError)
  const validRange=!from||!through||from<=through
  const result=compareStored(ready&&validRange?selected.map((id,i)=>({id,points:queries[i].data?.points??[]})):[],from,through)
  const label=(id:number)=>{const s=stocks.data?.find(s=>s.id===id);return s?`${s.symbol} · ${s.exchange}`:String(id)}
  const all=result.rows.flatMap(r=>r.values), lo=Math.min(0,...all),hi=Math.max(0,...all),span=Math.max(1,hi-lo)
  const visible=result.rows.filter(r=>filter==='all'||(filter==='positive'&&r.values.at(-1)!>0)||(filter==='volume'&&r.relativeVolume!=null&&r.relativeVolume>=1.5)||(filter==='bullish'&&r.trend===1))
  return <><div className="page-heading"><div><span className="eyebrow">RESEARCH LAB</span><h1>Compare & screen</h1><p>Compare up to eight selected instruments using stored daily bars. No broker calls. Optional dates restrict the loaded window.</p></div></div>
  <Panel title="Select instruments" subtitle="Comparison uses the intersection of stored trading dates, not forward-filled prices.">
    {stocks.isPending?<Loading/>:stocks.isError?<ErrorState error={stocks.error}/>:<div className="chart-toolbar"><label className="inline-label">Instrument<select value={draft} onChange={e=>setDraft(e.target.value)}><option value="">Choose…</option>{stocks.data.map(s=><option key={s.id} value={s.id}>{s.symbol} · {s.exchange}</option>)}</select></label><button className="button" disabled={!draft||selected.length>=8||selected.includes(Number(draft))} onClick={()=>{setSelected(v=>[...v,Number(draft)]);setDraft('')}}>Add</button><label className="inline-label">Stored bars<select value={limit} onChange={e=>setLimit(Number(e.target.value))}>{[50,100,250,500].map(n=><option key={n}>{n}</option>)}</select></label><button className="button" onClick={()=>queries.forEach(q=>void q.refetch())} disabled={!selected.length||queries.some(q=>q.isFetching)}>Refresh</button></div>}
    <div className="chart-toolbar"><label className="inline-label">From (optional)<input type="date" value={from} onChange={e=>setFrom(e.target.value)}/></label><label className="inline-label">Through (optional)<input type="date" value={through} onChange={e=>setThrough(e.target.value)}/></label><button className="button" onClick={()=>{setFrom('');setThrough('')}}>Clear dates</button></div>{!validRange&&<p role="alert">Start date must not follow end date.</p>}<div className="overlay-controls">{selected.map(id=><button key={id} className="button" onClick={()=>setSelected(v=>v.filter(n=>n!==id))}>{label(id)} ×</button>)}</div>
  </Panel>
  <Panel title="Normalized price returns" subtitle={result.dates.length>=2?`${result.dates[0]} to ${result.dates.at(-1)} · ${result.dates.length} common observations`:'At least two common observations required'}>
    {!selected.length?<Empty text="Choose instruments to compare."/>:queries.some(q=>q.isError)?<ErrorState error={queries.find(q=>q.isError)?.error}/>:!ready?<Loading/>:!result.rows.length?<Empty text="Insufficient overlapping stored history."/>:<><svg viewBox="0 0 700 250" role="img" aria-label="Normalized stored price returns" style={{width:'100%',maxHeight:350}}>{[0,1,2,3,4].map(i=><g key={i}><line x1="60" x2="680" y1={15+i*53} y2={15+i*53} stroke="#334155"/><text x="5" y={19+i*53} fill="currentColor" fontSize="11">{number(hi-i*span/4)}%</text></g>)}{result.rows.map((r,i)=><polyline key={r.id} fill="none" stroke={colors[i]} strokeWidth="2" points={r.values.map((v,j)=>`${60+j*620/(r.values.length-1)},${15+(hi-v)*212/span}`).join(' ')}/>)}<text x="60" y="246" fill="currentColor" fontSize="11">{result.dates[0]}</text><text x="680" y="246" textAnchor="end" fill="currentColor" fontSize="11">{result.dates.at(-1)}</text></svg><div className="overlay-controls">{result.rows.map((r,i)=><span key={r.id} style={{color:colors[i]}}>● {label(r.id)}</span>)}</div></>}
  </Panel>
  <Panel title="Selected-universe screener" subtitle="Metrics as of the last common date. Not market-wide coverage." action={<select aria-label="Screen filter" value={filter} onChange={e=>setFilter(e.target.value)}><option value="all">All</option><option value="positive">Positive return</option><option value="volume">Relative volume ≥ 1.5×</option><option value="bullish">Bullish Supertrend</option></select>}>
    {!visible.length?<Empty text="No matching rows with sufficient common history."/>:<div className="table-wrap"><table><thead><tr><th>Instrument</th><th>Return</th><th>RSI</th><th>Relative volume</th><th>Trend</th><th>Observed return SD</th></tr></thead><tbody>{visible.map(r=><tr key={r.id}><td><Link to={`/stocks/${r.id}`}>{label(r.id)}</Link></td><td className={tone(r.values.at(-1))}>{percent(r.values.at(-1))}</td><td>{number(r.rsi)}</td><td>{r.relativeVolume==null?'—':`${number(r.relativeVolume)}×`}</td><td>{r.trend===1?'Bullish':r.trend===-1?'Bearish':'—'}</td><td>{number(r.volatility)}{r.volatility==null?'':'%'}</td></tr>)}</tbody></table></div>}
    <p className="chart-note">Raw price returns, not total returns. SD is sample standard deviation between common observations, not annualized; gaps may span multiple sessions.</p>
  </Panel></>
}
