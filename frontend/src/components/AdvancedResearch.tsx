import { useQuery } from '@tanstack/react-query'
import { research } from '../api/research'
import type { Interval } from '../types/market'
import { dateTime, number } from '../utils/format'
import { ErrorState, Loading, Metric, Panel } from './UI'
export function AdvancedResearch({id,interval,limit}:{id:number;interval:Interval;limit:number}) {
  const query=useQuery({queryKey:['advanced',id,interval,limit],queryFn:({signal})=>research.advanced(id,interval,limit,signal)})
  const p=query.data?.points.at(-1)
  return <Panel title="Advanced indicators" subtitle="Stored completed bars · fixed reference periods" action={<button className="button" onClick={()=>void query.refetch()} disabled={query.isFetching}>Refresh</button>}>
    {query.isPending?<Loading/>:query.isError?<ErrorState error={query.error}/>:<><div className="metric-grid four compact">
      <Metric label="Bollinger middle (20)" value={number(p?.bollingerMiddle)}/><Metric label="Bollinger upper / lower (2σ)" value={`${number(p?.bollingerUpper)} / ${number(p?.bollingerLower)}`}/>
      <Metric label="ADX (14)" value={number(p?.adx)}/><Metric label="Stochastic RSI (14/14)" value={number(p?.stochasticRsi)}/>
      <Metric label="OBV (loaded window)" value={number(p?.obv,0)}/><Metric label="Observed VWAP proxy" value={number(p?.observedVwap)} note="Intraday only; typical price × volume"/>
      <Metric label="Relative volume (20 prior bars)" value={p?.relativeVolume==null?'—':`${number(p.relativeVolume)}×`}/><Metric label="Last stored bar" value={dateTime(p?.timestamp)}/>
    </div><p className="chart-note">Missing warm-up values are unavailable. VWAP is a candle-based estimate over loaded session bars, not trade-level VWAP. OBV is relative to the loaded window. Stored bars may be incomplete or unadjusted for corporate actions.</p></>}
  </Panel>
}
