import { useEffect, useRef, useState } from 'react'
import { createChart, CandlestickSeries, HistogramSeries, LineSeries, ColorType, CrosshairMode, createSeriesMarkers } from 'lightweight-charts'
import type { Time, UTCTimestamp, SeriesMarker } from 'lightweight-charts'
import type { AdvancedPoint } from '../api/research'
import type { AnalysisPoint, Interval } from '../types/market'
import { ordered } from '../utils/analytics'
import { istDate } from '../utils/format'
export interface Overlays { sma: boolean; ema: boolean; supertrend: boolean; volume: boolean; rsi: boolean; macd: boolean; signals: boolean; bollinger: boolean; vwap: boolean }
export const initialOverlays: Overlays = { sma: true, ema: true, supertrend: true, volume: true, rsi: true, macd: true, signals: true, bollinger: false, vwap: false }
const timeFor = (timestamp: string, interval: Interval): Time => interval === 'ONE_DAY' ? istDate(timestamp) : Math.floor(Date.parse(timestamp) / 1000) as UTCTimestamp
export function FinancialChart({ points, interval, overlays, advanced }: { points: AnalysisPoint[]; interval: Interval; overlays: Overlays; advanced?: AdvancedPoint[] }) {
  const container = useRef<HTMLDivElement>(null), frame = useRef<HTMLDivElement>(null)
  const [fullError,setFullError]=useState(false)
  useEffect(() => {
    const el = container.current
    if (!el) return
    // Lightweight Charts requires strictly increasing unique time values.
    const data = [...new Map(ordered(points).map(p => [timeFor(p.timestamp, interval), p])).values()]
    if (!data.length) return
    const height = 350 + (overlays.volume ? 100 : 0) + (overlays.rsi ? 125 : 0) + (overlays.macd ? 145 : 0)
    const chart = createChart(el, {
      width: Math.max(el.clientWidth, 1), height,
      layout: { background: { type: ColorType.Solid, color: '#101722' }, textColor: '#94a3b8', attributionLogo: true },
      grid: { vertLines: { color: '#202b3a' }, horzLines: { color: '#202b3a' } },
      crosshair: { mode: CrosshairMode.Normal },
      rightPriceScale: { borderColor: '#2a3545' },
      timeScale: { borderColor: '#2a3545', timeVisible: interval !== 'ONE_DAY', secondsVisible: false,
        tickMarkFormatter: (time: Time) => typeof time === 'number' ? new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false }).format(new Date(time * 1000)) : typeof time === 'string' ? time.slice(5) : `${time.month}/${time.day}` },
      localization: { timeFormatter: (time: Time) => typeof time === 'number' ? new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', dateStyle: 'medium', timeStyle: 'short' }).format(new Date(time * 1000)) + ' IST' : typeof time === 'string' ? time : `${time.year}-${time.month}-${time.day}` },
    })
    const candles = chart.addSeries(CandlestickSeries, { upColor: '#2bc99b', downColor: '#f06b78', borderVisible: false, wickUpColor: '#2bc99b', wickDownColor: '#f06b78' })
    candles.setData(data.map(p => ({ time: timeFor(p.timestamp, interval), open: p.open, high: p.high, low: p.low, close: p.close })))
    const line = (key: 'sma' | 'ema' | 'supertrend' | 'rsi' | 'macd' | 'macdSignal', color: string, pane: number, title: string) => {
      const series = chart.addSeries(LineSeries, { color, lineWidth: 2, title, priceLineVisible: false, lastValueVisible: true }, pane)
      series.setData(data.map(p => { const value = p[key]; const time = timeFor(p.timestamp, interval); return value == null || !Number.isFinite(value) ? { time } : { time, value } }))
      return series
    }
    if (overlays.sma) line('sma', '#e8b65b', 0, 'SMA')
    if (overlays.ema) line('ema', '#62b8ff', 0, 'EMA')
    if (overlays.supertrend) line('supertrend', '#a78bfa', 0, 'Supertrend')
    const advancedByTime = new Map((advanced ?? []).map(p => [p.timestamp, p]))
    const extraLine = (key: 'bollingerUpper' | 'bollingerLower' | 'bollingerMiddle' | 'observedVwap', color: string, title: string) => {
      const series = chart.addSeries(LineSeries, { color, lineWidth: 1, title, priceLineVisible: false })
      series.setData(data.map(p => { const time = timeFor(p.timestamp, interval), value = advancedByTime.get(p.timestamp)?.[key]; return value == null || !Number.isFinite(value) ? { time } : { time, value } }))
    }
    if (overlays.bollinger) { extraLine('bollingerUpper', '#8aa4cf', 'BB upper'); extraLine('bollingerMiddle', '#8aa4cf', 'BB mid'); extraLine('bollingerLower', '#8aa4cf', 'BB lower') }
    if (overlays.vwap && interval !== 'ONE_DAY') extraLine('observedVwap', '#f97316', 'Observed VWAP')
    if (overlays.signals) {
      const markers: SeriesMarker<Time>[] = data.flatMap(p => {
        if (p.supertrendSignal !== 'BUY' && p.supertrendSignal !== 'SELL') return []
        const buy = p.supertrendSignal === 'BUY'
        return [{ time: timeFor(p.timestamp, interval), position: buy ? 'belowBar' as const : 'aboveBar' as const, shape: buy ? 'arrowUp' as const : 'arrowDown' as const, color: buy ? '#2bc99b' : '#f06b78', text: p.supertrendSignal }]
      })
      createSeriesMarkers(candles, markers)
    }
    let pane = 1
    if (overlays.volume) {
      const series = chart.addSeries(HistogramSeries, { title: 'Volume', priceFormat: { type: 'volume' }, priceLineVisible: false }, pane++)
      series.setData(data.map(p => ({ time: timeFor(p.timestamp, interval), value: p.volume, color: p.close >= p.open ? '#2bc99b88' : '#f06b7888' })))
    }
    if (overlays.rsi) {
      const rsi = line('rsi', '#c4a5ff', pane++, 'RSI')
      for (const price of [30, 70]) rsi.createPriceLine({ price, color: '#64748b', lineWidth: 1, lineStyle: 2, axisLabelVisible: true, title: '' })
    }
    if (overlays.macd) {
      const hist = chart.addSeries(HistogramSeries, { title: 'Histogram', priceLineVisible: false }, pane)
      hist.setData(data.map(p => p.macdHistogram == null ? { time: timeFor(p.timestamp, interval) } : { time: timeFor(p.timestamp, interval), value: p.macdHistogram, color: p.macdHistogram >= 0 ? '#2bc99b88' : '#f06b7888' }))
      line('macd', '#62b8ff', pane, 'MACD'); line('macdSignal', '#e8b65b', pane, 'Signal')
    }
    const panes = chart.panes()
    if (panes.length > 1) { panes[0].setHeight(350); for (let i = 1; i < panes.length; i++) panes[i].setHeight(i === panes.length - 1 && overlays.macd ? 145 : 110) }
    chart.timeScale().fitContent()
    const observer = new ResizeObserver(() => { if (el.clientWidth > 0) chart.applyOptions({ width: el.clientWidth }) })
    observer.observe(el)
    return () => { observer.disconnect(); chart.remove() }
  }, [points, interval, overlays, advanced])
  return <div ref={frame} className="research-chart-frame"><div className="chart-toolbar"><button className="button" onClick={()=>{setFullError(false);const el=frame.current;if(!el?.requestFullscreen){setFullError(true);return}void (document.fullscreenElement===el?document.exitFullscreen():el.requestFullscreen()).catch(()=>setFullError(true))}}>Toggle full screen</button>{fullError&&<small role="status">Full screen unavailable in this browser.</small>}</div><div className="chart" ref={container} aria-label="Interactive price, volume and technical indicator chart"/></div>
}
