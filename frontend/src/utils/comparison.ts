import type { AnalysisPoint } from '../types/market.ts'
import { istDate } from './format.ts'
import { ordered, change } from './analytics.ts'
export function compareStored(inputs: {id:number; points:AnalysisPoint[]}[], from = '', through = '') {
  if(!inputs.length)return {dates:[] as string[],rows:[] as {id:number;values:number[];rsi:number|null;relativeVolume:number|null;trend:number|null;volatility:number|null}[]}
  const maps=inputs.map(i=>new Map(ordered(i.points).filter(p=>Number.isFinite(p.close)&&p.close>0).map(p=>[istDate(p.timestamp),p])))
  const dates=[...maps[0].keys()].filter(d=>(!from||d>=from)&&(!through||d<=through)&&maps.every(m=>m.has(d))).sort()
  if(dates.length<2)return {dates,rows:[]}
  const rows=inputs.map((input,i)=>{
    const map=maps[i], first=map.get(dates[0])!,last=map.get(dates.at(-1)!)!
    const values=dates.map(d=>change(map.get(d)!.close,first.close)!)
    const prior=[...map.entries()].filter(([d])=>d<dates.at(-1)!).slice(-20).map(([,p])=>p.volume)
    const avg=prior.length===20?prior.reduce((a,b)=>a+b,0)/20:0
    const returns=dates.slice(1).map((d,j)=>change(map.get(d)!.close,map.get(dates[j])!.close)!)
    const mean=returns.reduce((a,b)=>a+b,0)/returns.length
    const volatility=returns.length>=2?Math.sqrt(returns.reduce((a,b)=>a+(b-mean)**2,0)/(returns.length-1)):null
    return {id:input.id,values,rsi:last.rsi,relativeVolume:avg>0?last.volume/avg:null,trend:last.supertrendDirection,volatility}
  })
  return {dates,rows}
}
