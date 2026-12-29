import { useEffect, useRef, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { createChart, CandlestickSeries, ColorType } from 'lightweight-charts'
import type { ISeriesApi, IChartApi, UTCTimestamp, Time } from 'lightweight-charts'
import { research } from '../api/research'
import { dateTime, money } from '../utils/format'
import { ErrorState, Panel } from './UI'
export function LivePilotChart({id}:{id:number}) {
  const [running,setRunning]=useState(false)
  const query=useQuery({queryKey:['live-pilot',id],queryFn:({signal})=>research.live(id,signal),enabled:running,refetchInterval:running?3000:false,staleTime:0})
  const container=useRef<HTMLDivElement>(null), series=useRef<ISeriesApi<'Candlestick'>|null>(null), chartRef=useRef<IChartApi|null>(null), fitted=useRef(false)
  useEffect(()=>{
    if(!running || !container.current)return
    const el=container.current
    const chart=createChart(el,{width:Math.max(1,el.clientWidth),height:300,layout:{background:{type:ColorType.Solid,color:'#101722'},textColor:'#94a3b8',attributionLogo:true},timeScale:{timeVisible:true,secondsVisible:false,tickMarkFormatter:(t:Time)=>typeof t==='number'?new Intl.DateTimeFormat('en-IN',{timeZone:'Asia/Kolkata',hour:'2-digit',minute:'2-digit',hour12:false}).format(new Date(t*1000)):String(t)},localization:{timeFormatter:(t:Time)=>typeof t==='number'?dateTime(new Date(t*1000).toISOString()):String(t)}})
    chartRef.current=chart;fitted.current=false
    series.current=chart.addSeries(CandlestickSeries,{upColor:'#2bc99b',downColor:'#f06b78',borderVisible:false})
    const observer=new ResizeObserver(()=>chart.applyOptions({width:Math.max(1,el.clientWidth)}));observer.observe(el)
    chart.timeScale().scrollToRealTime()
    return()=>{observer.disconnect();series.current=null;chartRef.current=null;chart.remove()}
  },[running])
  const data=running&&!query.isError?query.data:undefined
  useEffect(()=>{const bars=data?.bars??[];series.current?.setData(bars.map(b=>({...b,time:Math.floor(Date.parse(b.timestamp)/1000) as UTCTimestamp})));if(!bars.length)fitted.current=false;else if(!fitted.current){chartRef.current?.timeScale().fitContent();fitted.current=true}},[data,running])
  return <Panel title="Live price pilot" subtitle="Administrator-only · sampled 1-minute price bars, never confirmed candles" action={<button className="button" onClick={()=>setRunning(v=>!v)}>{running?'Stop viewing':'View pilot'}</button>}>
    {!running?<p className="muted">The operator must enable an authorized, verified-session pilot on the backend. Viewing does not subscribe to the broker or make REST quote calls.</p>:<><p role="status">{query.isError?'Unavailable':data?.state.replaceAll('_',' ')??'Connecting to local API'} · {dateTime(data?.lastTick)} · {money(data?.bars.at(-1)?.close)}</p>{query.isError&&<ErrorState error={query.error}/>}<div ref={container} aria-label="Provisional observed price chart"/><p className="chart-note">Updates from the local backend every 3 seconds. Gaps, reconnects and sampled ticks can omit trades. No volume or live signals; no data is written to historical candles. Stop viewing only stops browser polling.</p></>}
  </Panel>
}
